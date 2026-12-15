"""Compile the two approved offline GLBs into the mod's six-joint mesh streams.

Run with Python 3 and NumPy after building the design viewer. The JAR build
uses the checked-in results and never requires local Blender source files.
"""
import gzip
import io
import json
from pathlib import Path
import struct
import zlib
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
WEB = ROOT / 'design/crimson-zip/infinity-fit/web'
ASSETS = ROOT / 'src/main/resources/assets/elinarcurios'
JOINTS = ['Torso', 'Head', 'Arm.L', 'Arm.R', 'Leg.L', 'Leg.R']
AXES = np.array([1, -1, -1], dtype=np.float32)
PALETTE = {}


def load(path):
    raw = path.read_bytes()
    assert struct.unpack_from('<4sII', raw) == (b'glTF', 2, len(raw))
    end = 20 + struct.unpack_from('<I', raw, 12)[0]
    doc = json.loads(raw[20:end])

    def view(desc, size, dtype, count):
        block = doc['bufferViews'][desc['bufferView']]
        pos = end + 8 + block.get('byteOffset', 0) + desc.get('byteOffset', 0)
        step = np.dtype(dtype).itemsize
        return np.ndarray((count, size), dtype, raw, pos, (block.get('byteStride', step*size), step))

    def read(index):
        a = doc['accessors'][index]
        size = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4}[a['type']]
        dtype = {5121: 'u1', 5123: '<u2', 5125: '<u4', 5126: '<f4'}
        tp = dtype[a['componentType']]
        result = (view(a, size, tp, a['count']).copy() if 'bufferView' in a
                  else np.zeros((a['count'], size), dtype=tp))
        if 'sparse' in a:
            sparse = a['sparse']
            indices = sparse['indices']
            rows = view(indices, 1, dtype[indices['componentType']], sparse['count'])
            result[rows.ravel()] = view(sparse['values'], size, tp, sparse['count'])
        return result
    return doc, read


def palette_uv(pbr, length):
    rgba = np.array(pbr.get('baseColorFactor', [1, 1, 1, 1]), dtype=float)
    rgb = rgba[:3]
    rgba[:3] = np.where(rgb < .0031308, rgb*12.92, 1.055 * rgb**(1/2.4) - .055)
    color = bytes(np.rint(rgba*255).astype('u1'))
    slot = PALETTE.setdefault(color, len(PALETTE))
    assert slot < 256
    return np.tile(((slot % 16 + .5)/16, (slot // 16 + .5)/16), (length, 1))


def write_palette():
    # A constant-UV texel tile per material. No external textures except the
    # original backpack print and animated window already present in the mod.
    colors = list(PALETTE) + [bytes(4)]*(256-len(PALETTE))
    rgba = b''.join((b'\0'+b''.join(c*4 for c in colors[r:r+16]))*4 for r in range(0, 256, 16))
    def chunk(tag, payload):
        return struct.pack('>I', len(payload))+tag+payload+struct.pack('>I', zlib.crc32(tag+payload))
    png = (b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR', struct.pack('>2I5B', 64, 64, 8, 6, 0, 0, 0))
           +chunk(b'IDAT', zlib.compress(rgba, 9))+chunk(b'IEND', b''))
    (ASSETS/'textures/models/fantasy_cat.png').write_bytes(png)


def string(value):
    return struct.pack('>H', len(value))+value.encode('ascii')


def compile_rig(source, output):
    doc, read = load(WEB/source)
    nodes = doc['nodes']
    joints = [nodes[i]['name'] for i in doc['skins'][0]['joints']]
    assert sorted(joints) == sorted(JOINTS)
    order = np.array([JOINTS.index(n) for n in joints])
    groups = {}
    for node in nodes:
        if 'mesh' not in node:
            continue
        name = node['name'].removeprefix('CZ_Swim').removeprefix('CZ_').removeprefix('Swim_')
        mesh = doc['meshes'][node['mesh']]
        shapes = tuple(mesh.get('extras', {}).get('targetNames', []))
        for prim in mesh['primitives']:
            attr = prim['attributes']
            mat = doc['materials'][prim['material']]
            pbr = mat['pbrMetallicRoughness']
            kind = name
            pos = read(attr['POSITION'])*AXES*16 + [0, 24, 0]
            normal = read(attr['NORMAL'])*AXES
            if 'baseColorTexture' in pbr:
                assert name in ('Window','Pack')
                if name == 'Pack':
                    kind = 'Print'
                uv = read(attr['TEXCOORD_0'])
            else:
                uv = palette_uv(pbr, len(pos))
            indices = read(prim['indices']).ravel().astype(np.int64)
            assert indices.max() < len(pos) and len(indices) % 3 == 0
            weights = read(attr['WEIGHTS_0'])
            assert np.allclose(weights.sum(1), 1) and not weights[:, 2:].any()
            ids = order[read(attr['JOINTS_0'])]
            assert len(prim.get('targets', [])) == len(shapes)
            morphs = []
            for target in prim.get('targets', []):
                dp = read(target['POSITION'])*AXES*16 if 'POSITION' in target else np.zeros_like(pos)
                dn = read(target['NORMAL'])*AXES if 'NORMAL' in target else np.zeros_like(normal)
                morphs.append(np.column_stack([dp, dn]))
            groups.setdefault((kind, shapes), []).append(
                (np.column_stack([pos, normal, uv]), indices, ids[:, :2], weights[:, 1], morphs))

    # Fail during export if a design edit breaks a runtime variant or pose.
    required = set('Body ArmL ArmR LegL LegR Face Eyes Halo Ears Hair Tail PackTail Harness Pack Print Window'.split())
    if output == 'swim':
        required.update('ArmLPlain ArmRPlain LegLPlain LegRPlain'.split())
        keys = {'Hair': ('TuckL', 'TuckR'), 'PackTail': ('SweepL', 'SweepR'),
                'Tail': ('SweepL', 'SweepR', 'Stride')}
    else:
        required.update('Zipper CollarZip Hood HoodHair Shell Dark Clear'.split())
        keys = {'Hair': ('Tuck',), 'PackTail': ('Sweep', 'Glide'), 'Tail': ('Sweep',),
                'CollarZip': ('CollarSlide',)}
    expected = {(part, keys.get(part, ())) for part in required}
    if set(groups) != expected:
        raise ValueError(f'{source}: unexpected or missing groups {set(groups) ^ expected}')

    dest = ASSETS/'models/fantasy_cat'
    dest.mkdir(exist_ok=True)
    buf = io.BytesIO()
    buf.write(struct.pack('>4sI', b'CAT1', len(groups)))
    local = {n['name']: np.array(n['translation']) for n in nodes if n['name'] in JOINTS}
    for joint in JOINTS:
        pivot = local[joint] if joint == 'Torso' else local['Torso']+local[joint]
        buf.write(np.asarray(pivot*AXES*16+[0, 24, 0], dtype='>f4').tobytes())
    total = 0
    for (name, shapes), primitives in groups.items():
        vertices, indices, bones, weights, morphs = zip(*primitives)
        offsets = np.cumsum([0]+list(map(len, vertices)))
        vertices, bones, weights = np.vstack(vertices), np.vstack(bones), np.hstack(weights)
        triangles = np.hstack([i+off for i, off in zip(indices, offsets)])
        assert np.isfinite(vertices).all() and len(vertices) < 100000 and len(triangles) < 500000
        assert np.all((weights >= 0) & (weights <= 1))
        if name.startswith('Leg'):
            assert abs(vertices[:, 1].max() - 24) < .001, f'{name}: sole no longer at ground level'
        rigid = int(bones[0, 0]) if (bones[:, 0] == bones[0, 0]).all() and not weights.any() else -1
        buf.write(string(name))
        buf.write(struct.pack('>bBII', rigid, len(shapes), len(vertices), len(triangles)))
        buf.write(vertices.astype('>f4').tobytes())
        buf.write(triangles.astype('>u4').tobytes())
        if rigid < 0:
            buf.write(bones.astype('u1').tobytes())
            buf.write(weights.astype('>f4').tobytes())
        for shape, deltas in zip(shapes, zip(*morphs)):
            assert all(np.isfinite(delta).all() for delta in deltas)
            buf.write(string(shape))
            buf.write(np.vstack(deltas).astype('>f4').tobytes())
        total += len(triangles)//3
    target = dest/(output+'.mesh.gz')
    target.write_bytes(gzip.compress(buf.getvalue(), compresslevel=7, mtime=0))
    print(output, len(groups), 'parts,', total, 'triangles,', target.stat().st_size, 'bytes')


if __name__ == '__main__':
    compile_rig('Swim-All.glb', 'swim')
    compile_rig('All.glb', 'stellar')
    write_palette()
