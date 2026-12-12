// Node 22+. Generate the Celestial Wand's glyph and metalwork atlas. No fonts or source images.
'use strict'
const { crc32, deflateSync } = require('node:zlib')
const { writeFileSync } = require('node:fs')
const { resolve } = require('node:path')
const W = 1024, H = 1024
const rodPixels = 36 * 16
const bytes = Buffer.alloc((W * 4 + 1) * H)
const clamp = t => Math.max(0, Math.min(1, t))
const rgb = s => [s >> 16, (s >> 8) & 255, s & 255]
const mix = (a, b, t) => a.map((v, i) => v + (b[i] - v) * clamp(t))
function noise(x, y, seed = 0) {
  let v = Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(seed, 982451653)
  v = Math.imul(v ^ (v >>> 13), 1274126177)
  return ((v ^ (v >>> 16)) >>> 0) / 4294967296
}
function pixel(x, y, col, alpha = 1) {
  const i = 1 + x * 4 + y * (W * 4 + 1)
  if (alpha < 0.005) return
  for (let j = 0; j < 3; j++) bytes[i + j] = Math.round(255 * clamp(col[j] / 255))
  bytes[i + 3] = Math.round(255 * clamp(alpha))
}

// Each stroke uses a 15 x 15 lattice. A single coordinate is a floating point of light.
const glyphs = [
  '7,1 7,13 10,10|2,4 5,7 9,7 12,4|4,3 7,6 10,3|3,10|11,1',
  '3,2 3,7 7,11 11,7 11,2|7,1 9,3 7,5 5,3 7,1|7,8 7,13|1,9|13,9',
  '2,4 5,1 8,4 5,7 2,4|8,4 11,7 8,10 5,7|8,10 8,13|2,9 5,12|12,3',
  '2,5 7,1 12,5 9,8 5,8 3,10 6,13|7,4 7,10|10,11 12,13|2,2',
  '2,3 5,6 9,6 12,3|7,1 7,9 4,12|3,6 3,9 6,9|9,9 12,12 12,7|7,13',
  '1,6 4,3 7,6 10,3 13,6|7,1 7,13|3,7 3,10 7,13 11,10 11,7|5,8|9,8',
  '7,1 3,5 7,9 11,5 7,1|1,5 4,5|10,5 13,5|7,5|7,9 7,13 10,10|3,11',
  '10,1 5,1 2,4 2,8 6,12 10,8 7,5 5,7|6,12 6,13|10,3 13,6 13,9|11,12',
  '3,1 3,6 7,10 11,6 11,4 9,4 7,6 5,4|7,1 7,3|7,10 7,13|2,9 4,11|12,9',
  '1,3 5,7 1,11|13,3 9,7 13,11|7,1 7,4 4,7 7,10 10,7 7,4|7,10 7,13|7,7',
  '4,1 10,7 4,13 4,10|10,1 7,4 4,7 7,10|1,5 3,7 1,9|12,5 12,9|10,12',
  '7,1 7,6 3,10 6,13 9,10 7,8|2,2 2,5 5,8|12,2 12,5 9,8|4,3|10,3|12,11',
  '2,1 5,4 9,4 12,1|7,4 7,13|4,7 1,10|10,7 13,10|5,10 7,8 9,10|7,1',
  '7,1 10,4 7,7 4,4 7,1|2,5 7,10 12,5|4,13 7,10 10,13|2,9|12,9',
  '2,2 5,5 2,8 5,11 8,8 5,5 9,1|8,8 11,5 13,7|11,9 7,13|1,12',
  '3,3 3,7 7,11 11,7 11,3|7,1 7,7 9,5|1,1|13,1|2,10 5,13|12,10 9,13',
  '6,1 2,5 7,10 12,5 8,1|4,5 10,5|7,5 7,13|3,10|11,10',
  '2,4 6,8 6,13 3,10|12,4 8,8 8,13 11,10|3,1 7,5 11,1|7,1|1,7|13,7',
  '2,3 5,6 5,9 7,11 9,9 9,6 12,3|4,1 7,4 10,1|7,4 7,7|3,8 1,10|11,8 13,10|7,13',
  '2,1 5,4 2,7 5,10 9,10 12,7 9,4 5,4|9,4 12,1|7,7|4,13 7,10 10,13',
  '3,1 7,5 11,1|7,5 7,11 9,13|4,5 1,8 4,11 7,8 10,11 13,8 10,5|7,1',
  '7,1 2,6 7,11 12,6 7,1|4,4 7,7 10,4|7,7 7,13|2,10 4,12|12,10 10,12',
  '7,1 7,13|3,2 1,4 4,7 10,7 13,4 11,2|3,12 7,8 11,12|4,4|10,4',
  '7,1 4,4 7,7 10,4 7,1|2,5 2,8 7,13 12,8 12,5|4,8 7,11 10,8|1,2|13,2',
]
const spectrum = [0xd266ff, 0x8761ff, 0x4190ff, 0x23edff, 0x26ffaf, 0xb5f84b, 0xffd342, 0xff843b, 0xff3952].map(rgb)

function distance(x, y, strokes) {
  let d = 100
  for (const path of strokes) {
    for (let i = 0; i < path.length; i++) {
      const [ax, ay] = path[i], [bx, by] = path[i + 1] || path[i]
      const dx = bx - ax, dy = by - ay
      const u = clamp(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy || 1))
      d = Math.min(d, Math.hypot(x - ax - u * dx, y - ay - u * dy))
    }
  }
  return d
}

// The moving front breaks strokes into little embers. Reverse the same strip to reform them.
glyphs.forEach((paths, row) => {
  const strokes = paths.split('|').map(s => s.split(' ').map(p => p.split(',').map(v => 2 * Number(v) + 1.5)))
  for (let y = 0; y < 32; y++) for (let x = 0; x < 32; x++) {
    const d = distance((x - 15.5) * 1.18 + 15.5, y, strokes)
    const ink = clamp(1.62 - d), aura = Math.exp(-d * d / 12)
    const hue = (row % 12 + y / 32) * (spectrum.length - 1) / 12
    const shade = mix(spectrum[Math.floor(hue)], spectrum[Math.floor(hue) + 1], hue % 1)
    const seed = noise(x, y, row), front = 0.42 * y / 32 + 0.18 * seed + 0.08 * noise(x >> 1, y >> 1, row)
    const edge = Math.min(x, y, 31 - x, 31 - y)
    for (let frame = 1; frame < 30; frame++) {
      const t = frame / 29, lit = clamp((t - front) / 0.32)
      const spark = seed > 0.86 ? clamp(1 - Math.abs(t - front - 0.06) * 10) : 0
      const alpha = Math.max(ink * lit, spark * Math.min(1, aura * 2), aura * 0.48 * lit * clamp(edge / 3))
      const color = mix(shade, [255, 255, 247], ink * (0.32 + seed * 0.18) + 0.53 * spark)
      pixel(frame * 32 + x, row * 32 + y, color, alpha)
    }
  }
})

// Carry the original copper borders and their gold wire from one collar to the other.
for (let y = 0; y < rodPixels; y++) for (let x = 0; x < 32; x++) {
  const edge = Math.min(x, 31 - x), end = Math.min(y, rodPixels - 1 - y), r = noise(x, y)
  const cloud = Math.sin(y * 0.044 + x * 0.2) * 0.5 + 0.5
  let col = mix(rgb(0x080824), rgb(0x462058), cloud * 0.65 + r * 0.09)
  let a = 0.76 + 0.12 * Math.cos(y / 22 + x / 6)
  if (r > 0.978) col = mix(col, rgb(0xcdb9ff), (r - 0.978) * 31)
  const u = Math.abs(x - 15.5), v = end - 16
  const diamond = u + Math.abs(v - 8)
  if ((u + v < 10 && v >= 0) || edge <= 5) { col = rgb(0x682532); a = 1 }
  if (diamond < 5) { col = rgb(diamond < 2 ? 0xffcf70 : 0x5e1e3b); a = 1 }
  if (diamond >= 5 && diamond < 7 || u + v >= 10 && u + v < 12 && u > 6 || edge === 3) {
    col = rgb(x < 16 ? 0xfac379 : 0xb76238)
    a = 1
  }
  if (v === 16 && u < 1) { col = rgb(0xffc893); a = 1 }
  pixel(960 + x, y, col, a)
}

// Longitudinal profile of the raised copper collars. The side and end share a dragon-eye inlay.
const bands = [0x411427, 0xe68a4b, 0xffd187, 0xffb15c, 0xc15328, 0x902918, 0x6b1c19, 0x310f1c, 0x511625,
  ...Array(20).fill(0xa73621), 0x561425, 0xa3331c, 0xffc06d, 0xffe69a, 0xe77b35, 0xab411e, 0x772021,
  0x9a2d1f, 0x651422, 0x451426, 0x391027, 0x15102d, 0x3f2445, 0x19112d, 0x692036, 0xffb55b, 0xe06b30,
  0x952a20, 0x521433, 0x25112e]
function inlay(u, v, base) {
  const d = u + v
  if (d >= 12) return base
  const ring = [0xfffde2, 0xffeea8, 0xffb443, 0xff7428, 0xc63218, 0x551128, 0x280f2c, 0x381530,
    0xd46735, 0xffdc82, 0x8c3321, 0x431329]
  return rgb(ring[Math.floor(d)])
}
for (let y = 0; y < 49; y++) for (let x = 0; x < 48; x++) {
  const u = Math.abs(x - 23.5), v = Math.abs(y - 18.5)
  let col = rgb(bands[y])
  if (y >= 9 && y <= 28) {
    col = mix(rgb(0x5e1624), rgb(0xe04b22), 0.95 - v * 0.09)
    if (Math.abs((u - 9) * 0.62 - v) < 1 && u > 11 || u - v > 18) col = rgb(0x671526)
    if (Math.abs((u - 10) * 0.62 - v) < 0.55 && u > 12) col = rgb(0xf4813d)
    if (Math.abs(u - 17) + v < 2) col = rgb(0xffc266)
    col = inlay(u, v, col)
  }
  const shine = 0.92 + 0.11 * Math.cos((x - 12) * 0.115) + 0.06 * noise(x, y)
  pixel(960 + x, rodPixels + y, col.map(c => c * shine * (u > 21 ? 0.73 : 1)))
}
for (let y = 0; y < 40; y++) for (let x = 0; x < 40; x++) {
  const u = Math.abs(x - 19.5), v = Math.abs(y - 19.5), d = Math.max(u, v)
  const rim = d > 17 ? 0xb34720 : d > 16 ? 0xffb56c : d > 14 ? 0x541525 : 0x36122c
  pixel(960 + x, rodPixels + 64 + y, inlay(u * 0.8, v * 0.8, rgb(rim)))
}

function uint(v) {
  const b = Buffer.alloc(4)
  b.writeUInt32BE(v)
  return b
}
function chunk(type, data) {
  const body = Buffer.concat([Buffer.from(type), data])
  return Buffer.concat([uint(data.length), body, uint(crc32(body))])
}
const png = Buffer.concat([Buffer.from('89504e470d0a1a0a', 'hex'),
  chunk('IHDR', Buffer.concat([uint(W), uint(H), Buffer.from([8, 6, 0, 0, 0])])),
  chunk('IDAT', deflateSync(bytes, { level: 9 })), chunk('IEND', Buffer.alloc(0))])
writeFileSync(resolve(__dirname, '../src/main/resources/assets/elinarcurios/textures/models/wand_elinar_atlas.png'), png)
