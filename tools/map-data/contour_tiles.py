"""Curvas de nivel para el mapa sin señal, calculadas de un PMTiles de altura del terreno.

Lee un PMTiles de Mapterhorn (WebP con la codificación «terrarium», 512 px) recortado a la región,
calcula las curvas de nivel de cada pedazo del zoom 12 y las guarda como MBTiles de vectores (capa
`contours`, propiedad `ele` en metros). `pmtiles convert` lo pasa luego a PMTiles. Cómo se usa y por
qué así está en `docs/features/mapa-sin-senal.md`, slice 5.

Sólo pide numpy y Pillow con WebP. Uso:

    python -I contour_tiles.py dem.pmtiles curvas.mbtiles
"""
import gzip
import io
import json
import sqlite3
import struct
import sys

import numpy as np
from PIL import Image

ZOOM = 12
INTERVAL_M = 20
EXTENT = 4096
DEM_TILE_PX = 512
UNITS_PER_PX = EXTENT // DEM_TILE_PX
# Tolerancia al simplificar, en unidades del pedazo (8 por pixel de altura): menos de un metro.
SIMPLIFY_UNITS = 2.0
# Curvas cerradas de menos de 10 pixeles de vuelta (unos 180 m) se descartan: en el terreno kárstico
# son cientos de circulitos que ensucian el mapa sin ayudar a leer la subida.
MIN_CLOSED_UNITS = 10 * UNITS_PER_PX


# ─────── Leer el PMTiles (versión 3) ───────

def read_varint(data, pos):
    shift = result = 0
    while True:
        byte = data[pos]
        pos += 1
        result |= (byte & 0x7F) << shift
        if byte < 0x80:
            return result, pos
        shift += 7


def zxy_to_tile_id(z, x, y):
    """El número de un pedazo en la curva de Hilbert de PMTiles, como `ZxyToID` de go-pmtiles."""
    acc = ((1 << (z * 2)) - 1) // 3
    s = 1 << (z - 1) if z > 0 else 0
    while s > 0:
        rx = s & x
        ry = s & y
        acc += ((3 * rx) ^ ry) * s
        if ry == 0:
            if rx != 0:
                x = (s - 1 - x) & 0xFFFFFFFF
                y = (s - 1 - y) & 0xFFFFFFFF
            x, y = y, x
        s >>= 1
    return acc


class PMTiles:
    def __init__(self, path):
        with open(path, "rb") as f:
            self.data = f.read()
        if self.data[:7] != b"PMTiles" or self.data[7] != 3:
            raise ValueError(f"{path} no es un PMTiles versión 3")
        fields = struct.unpack_from("<11Q", self.data, 8)
        self.root_offset, self.root_length = fields[0], fields[1]
        self.leaf_offset = fields[4]
        self.tile_offset = fields[6]
        self.internal_compression = self.data[97]
        self.tile_compression = self.data[98]
        self.min_zoom, self.max_zoom = self.data[100], self.data[101]
        self.bounds = [v / 1e7 for v in struct.unpack_from("<4i", self.data, 102)]

    def _directory(self, offset, length):
        raw = self.data[offset:offset + length]
        if self.internal_compression == 2:
            raw = gzip.decompress(raw)
        count, pos = read_varint(raw, 0)
        ids, runs, lengths, offsets = [], [], [], []
        last = 0
        for _ in range(count):
            delta, pos = read_varint(raw, pos)
            last += delta
            ids.append(last)
        for target in (runs, lengths):
            for _ in range(count):
                value, pos = read_varint(raw, pos)
                target.append(value)
        for i in range(count):
            value, pos = read_varint(raw, pos)
            offsets.append(offsets[i - 1] + lengths[i - 1] if value == 0 and i > 0 else value - 1)
        return list(zip(ids, runs, lengths, offsets))

    def tile(self, z, x, y):
        wanted = zxy_to_tile_id(z, x, y)
        offset, length = self.root_offset, self.root_length
        for _ in range(4):
            entries = self._directory(offset, length)
            found = None
            for entry in entries:
                if entry[0] > wanted:
                    break
                found = entry
            if found is None:
                return None
            tile_id, run, size, at = found
            if run == 0:
                offset, length = self.leaf_offset + at, size
                continue
            if wanted >= tile_id + run:
                return None
            data = self.data[self.tile_offset + at:self.tile_offset + at + size]
            return gzip.decompress(data) if self.tile_compression == 2 else data
        return None


# ─────── Altura ───────

def lon_to_x(lon, z):
    return int((lon + 180.0) / 360.0 * (1 << z))


def lat_to_y(lat, z):
    rad = np.radians(lat)
    return int((1.0 - np.log(np.tan(rad) + 1.0 / np.cos(rad)) / np.pi) / 2.0 * (1 << z))


def decode_terrarium(webp_bytes):
    rgb = np.asarray(Image.open(io.BytesIO(webp_bytes)).convert("RGB"), dtype=np.float32)
    return rgb[:, :, 0] * 256.0 + rgb[:, :, 1] + rgb[:, :, 2] / 256.0 - 32768.0


def stitched_elevation(dem, x0, x1, y0, y1):
    """La altura de todos los pedazos juntos, con un pixel de orilla repetido alrededor."""
    width, height = (x1 - x0 + 1) * DEM_TILE_PX, (y1 - y0 + 1) * DEM_TILE_PX
    grid = np.zeros((height, width), dtype=np.float32)
    for ty in range(y0, y1 + 1):
        for tx in range(x0, x1 + 1):
            data = dem.tile(ZOOM, tx, ty)
            if data is None:
                raise ValueError(f"falta el pedazo {ZOOM}/{tx}/{ty} en el PMTiles de altura")
            r, c = (ty - y0) * DEM_TILE_PX, (tx - x0) * DEM_TILE_PX
            grid[r:r + DEM_TILE_PX, c:c + DEM_TILE_PX] = decode_terrarium(data)
    return np.pad(smooth(grid), 1, mode="edge")


def smooth(grid):
    """Dos pasadas de promedio 3×3: quita el escalón de la medición sin mover las curvas."""
    for _ in range(2):
        padded = np.pad(grid, 1, mode="edge")
        grid = sum(
            padded[1 + dy:1 + dy + grid.shape[0], 1 + dx:1 + dx + grid.shape[1]]
            for dy in (-1, 0, 1) for dx in (-1, 0, 1)
        ) / 9.0
    return grid


# ─────── Curvas: cuadrados marchantes ───────

# Por cada caso (esquinas arriba-izq., arriba-der., abajo-der., abajo-izq. sobre la curva), los lados
# que une cada segmento: 0 arriba, 1 derecha, 2 abajo, 3 izquierda. Los casos 5 y 10 tienen dos
# lecturas; se decide con el promedio del centro.
SEGMENTS = {
    1: [(3, 2)], 2: [(2, 1)], 3: [(3, 1)], 4: [(0, 1)], 6: [(0, 2)], 7: [(3, 0)],
    8: [(3, 0)], 9: [(0, 2)], 11: [(0, 1)], 12: [(3, 1)], 13: [(2, 1)], 14: [(3, 2)],
}
SADDLE_HIGH = {5: [(3, 0), (2, 1)], 10: [(0, 1), (3, 2)]}
SADDLE_LOW = {5: [(0, 1), (3, 2)], 10: [(3, 0), (2, 1)]}


def contour_lines(z, level):
    """Las curvas de [level] en la rejilla [z], como listas de puntos (columna, fila) en pixeles."""
    a, b, c, d = z[:-1, :-1], z[:-1, 1:], z[1:, 1:], z[1:, :-1]
    case = (a > level) * 8 + (b > level) * 4 + (c > level) * 2 + (d > level) * 1
    rows, cols = np.nonzero((case != 0) & (case != 15))
    if rows.size == 0:
        return []
    width = z.shape[1]

    def edge_key(i, j, side):
        # Lado de arriba de (i, j) = lado de abajo de (i-1, j): la misma llave une las celdas.
        if side == 0:
            return (i * width + j) * 2
        if side == 2:
            return ((i + 1) * width + j) * 2
        if side == 3:
            return (i * width + j) * 2 + 1
        return (i * width + j + 1) * 2 + 1

    def edge_point(i, j, side):
        def t(p, q):
            return 0.5 if q == p else (level - p) / (q - p)
        ai, bi, ci, di = z[i, j], z[i, j + 1], z[i + 1, j + 1], z[i + 1, j]
        if side == 0:
            return j + t(ai, bi), i
        if side == 1:
            return j + 1, i + t(bi, ci)
        if side == 2:
            return j + t(di, ci), i + 1
        return j, i + t(ai, di)

    neighbours = {}
    points = {}
    for i, j in zip(rows.tolist(), cols.tolist()):
        k = int(case[i, j])
        if k in (5, 10):
            center = (z[i, j] + z[i, j + 1] + z[i + 1, j + 1] + z[i + 1, j]) / 4.0
            pairs = (SADDLE_HIGH if center > level else SADDLE_LOW)[k]
        else:
            pairs = SEGMENTS[k]
        for s0, s1 in pairs:
            k0, k1 = edge_key(i, j, s0), edge_key(i, j, s1)
            if k0 not in points:
                points[k0] = edge_point(i, j, s0)
            if k1 not in points:
                points[k1] = edge_point(i, j, s1)
            neighbours.setdefault(k0, []).append(k1)
            neighbours.setdefault(k1, []).append(k0)

    lines = []
    visited = set()
    # Primero las abiertas, desde una punta; luego las cerradas que quedan.
    starts = [k for k, n in neighbours.items() if len(n) == 1] + list(neighbours)
    for start in starts:
        if start in visited:
            continue
        line = [start]
        visited.add(start)
        current = start
        while True:
            nxt = next((n for n in neighbours[current] if n not in visited), None)
            if nxt is None:
                if len(line) > 2 and start in neighbours[current]:
                    line.append(start)
                break
            visited.add(nxt)
            line.append(nxt)
            current = nxt
        if len(line) >= 2:
            lines.append([points[k] for k in line])
    return lines


def simplify(points, tolerance):
    """Douglas-Peucker, sin recursión."""
    if len(points) < 3:
        return points
    keep = [False] * len(points)
    keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    while stack:
        first, last = stack.pop()
        (x0, y0), (x1, y1) = points[first], points[last]
        dx, dy = x1 - x0, y1 - y0
        norm = (dx * dx + dy * dy) ** 0.5
        best, index = -1.0, -1
        for i in range(first + 1, last):
            px, py = points[i]
            dist = abs(dy * (px - x0) - dx * (py - y0)) / norm if norm else ((px - x0) ** 2 + (py - y0) ** 2) ** 0.5
            if dist > best:
                best, index = dist, i
        if best > tolerance:
            keep[index] = True
            stack += [(first, index), (index, last)]
    return [p for p, k in zip(points, keep) if k]


def length(points):
    return sum(((x1 - x0) ** 2 + (y1 - y0) ** 2) ** 0.5 for (x0, y0), (x1, y1) in zip(points, points[1:]))


# ─────── Mapbox Vector Tile ───────

def varint(value):
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


def field(number, wire_type, payload):
    key = varint((number << 3) | wire_type)
    if wire_type == 2:
        return key + varint(len(payload)) + payload
    return key + payload


def zigzag(value):
    return (value << 1) ^ (value >> 31)


def encode_geometry(lines):
    commands = []
    cx = cy = 0
    for line in lines:
        commands.append((1 << 3) | 1)
        x, y = line[0]
        commands += [zigzag(x - cx), zigzag(y - cy)]
        cx, cy = x, y
        commands.append(((len(line) - 1) << 3) | 2)
        for x, y in line[1:]:
            commands += [zigzag(x - cx), zigzag(y - cy)]
            cx, cy = x, y
    return b"".join(varint(c) for c in commands)


def encode_tile(features_by_level):
    """Una capa `contours` con una entidad por curva: todas las líneas de esa altura juntas."""
    levels = sorted(features_by_level)
    features = b""
    for value_index, level in enumerate(levels):
        tags = varint(0) + varint(value_index)
        feature = (
            field(2, 2, tags)
            + field(3, 0, varint(2))
            + field(4, 2, encode_geometry(features_by_level[level]))
        )
        features += field(2, 2, feature)
    values = b"".join(field(4, 2, field(4, 0, varint(level))) for level in levels)
    layer = (
        field(15, 0, varint(2))
        + field(1, 2, b"contours")
        + features
        + field(3, 2, b"ele")
        + values
        + field(5, 0, varint(EXTENT))
    )
    return field(3, 2, layer)


# ─────── Todo junto ───────

def main(dem_path, out_path):
    dem = PMTiles(dem_path)
    west, south, east, north = dem.bounds
    x0, x1 = lon_to_x(west, ZOOM), lon_to_x(east, ZOOM)
    y0, y1 = lat_to_y(north, ZOOM), lat_to_y(south, ZOOM)
    grid = stitched_elevation(dem, x0, x1, y0, y1)
    print(f"altura de {(x1 - x0 + 1) * (y1 - y0 + 1)} pedazos: {grid.min():.0f} a {grid.max():.0f} m")

    out = sqlite3.connect(out_path)
    out.executescript(
        "DROP TABLE IF EXISTS metadata; DROP TABLE IF EXISTS tiles;"
        "CREATE TABLE metadata (name TEXT, value TEXT);"
        "CREATE TABLE tiles (zoom_level INTEGER, tile_column INTEGER, tile_row INTEGER, tile_data BLOB);"
    )
    total = 0
    for ty in range(y0, y1 + 1):
        for tx in range(x0, x1 + 1):
            r, c = (ty - y0) * DEM_TILE_PX, (tx - x0) * DEM_TILE_PX
            # El pedazo y un pixel de cada vecino: las curvas siguen sin cortes de un pedazo al otro.
            z = grid[r:r + DEM_TILE_PX + 2, c:c + DEM_TILE_PX + 2]
            lowest = int(np.floor(z.min() / INTERVAL_M)) * INTERVAL_M
            features = {}
            for level in range(max(lowest, INTERVAL_M), int(z.max()) + 1, INTERVAL_M):
                lines = []
                for line in contour_lines(z, level + 1e-3):
                    # Del centro del pixel (con la orilla de un pixel) a las unidades del pedazo.
                    units = [((px - 0.5) * UNITS_PER_PX, (py - 0.5) * UNITS_PER_PX) for px, py in line]
                    closed = units[0] == units[-1]
                    if closed and length(units) < MIN_CLOSED_UNITS:
                        continue
                    simple = simplify(units, SIMPLIFY_UNITS)
                    ints = [(round(x), round(y)) for x, y in simple]
                    ints = [p for i, p in enumerate(ints) if i == 0 or p != ints[i - 1]]
                    if len(ints) >= 2:
                        lines.append(ints)
                if lines:
                    features[level] = lines
            if not features:
                continue
            data = gzip.compress(encode_tile(features), 9)
            total += len(data)
            out.execute(
                "INSERT INTO tiles VALUES (?, ?, ?, ?)",
                (ZOOM, tx, (1 << ZOOM) - 1 - ty, data),
            )
    vector_layers = [{"id": "contours", "fields": {"ele": "Number"}, "minzoom": ZOOM, "maxzoom": ZOOM}]
    metadata = {
        "name": "Curvas de nivel",
        "format": "pbf",
        "type": "overlay",
        "minzoom": str(ZOOM),
        "maxzoom": str(ZOOM),
        "bounds": f"{west},{south},{east},{north}",
        "center": f"{(west + east) / 2},{(south + north) / 2},{ZOOM}",
        "attribution": "© Mapterhorn · Copernicus GLO-30",
        "json": json.dumps({"vector_layers": vector_layers}),
    }
    out.executemany("INSERT INTO metadata VALUES (?, ?)", metadata.items())
    out.commit()
    out.close()
    print(f"curvas cada {INTERVAL_M} m en {out_path}: {total / 1e6:.1f} MB comprimidas")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
