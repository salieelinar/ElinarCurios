// Rebuild with Node and @napi-rs/canvas 1.2.1. No fonts or GT icons are shipped by this script.
// Numerical readouts and the particle sprites are drawn by BeamVoidStorageRenderer in game.
'use strict'
const fs = require('node:fs')
const path = require('node:path')
const { createCanvas: layer } = require('@napi-rs/canvas')
const assets = path.resolve(__dirname, '../src/main/resources/assets/elinarcurios')
const java = path.resolve(__dirname, '../src/main/java/elinarcurios/gui')
const unit = 3,
  W = 488,
  H = 328,
  CW = 154,
  CH = 31
const atlas = layer(512 * unit, 608 * unit)
const c = atlas.getContext('2d')
c.scale(unit, unit)
const fonts = {
  text: '"Microsoft YaHei UI","Microsoft YaHei",sans-serif',
  title: '"Microsoft YaHei",sans-serif',
  en: '"Bahnschrift","Segoe UI",Arial,sans-serif',
  symbol: '"Cambria Math","Cambria",serif',
  n: 'Consolas,monospace',
}
const order = fs
  .readFileSync(path.join(java, 'BeamVoidDisplay.java'), 'utf8')
  .match(/ORDER\s*=\s*{([^}]+)}/)[1]
  .split(',')
  .map((x) => +x.trim())
const ids =
  'photon zboson wboson higgs graviton electron muon tau electron_neutrino muon_neutrino tau_neutrino proton neutron lambda omega eta jpsi upsilon alpha glueball pion'.split(
    ' ',
  )
const inks =
  'ff06ff b0b0b0 ffb064 fdf100 ffa000 09ff00 02ff89 02ffff 4800ff cee758 c556ea ff0000 0202ff 00caff ff6519 ff0800 00ffec 56ff9d ff00ff a2a200 c908ff'.split(
    ' ',
  )
function language(locale) {
  const source = fs.readFileSync(path.join(assets, 'lang', locale + '.lang'), 'utf8')
  return new Map(
    [...source.matchAll(/^elinarcurios\.beamvoid\.particle\.(\w+)=(.*?) \((.+)\)\s*$/gm)].map((m) => [
      m[1],
      { name: m[2], sym: m[3] },
    ]),
  )
}
const zh = language('zh_CN'),
  en = language('en_US')
const particles = ids.map((key, i) => ({ ...zh.get(key), en: en.get(key).name, ink: '#' + inks[i] }))
if (order.length !== 21 || new Set(order).size !== 21) throw Error('Check particle order')
const clamp = (x, lo = 0, hi = 1) => Math.min(hi, Math.max(lo, x))
const g = (x) => Math.exp(-x * x)
const TAU = Math.PI * 2
function randGen(v) {
  return () => {
    v = (1664525 * v + 1013904223) >>> 0
    return v / 4294967296
  }
}
function color(hex, a) {
  let h = parseInt(hex.replace('#', ''), 16)
  return 'rgba(' + (h >> 16) + ',' + ((h >> 8) & 255) + ',' + (h & 255) + ',' + clamp(a) + ')'
}
function box(x, y, w, h, k) {
  c.fillStyle = k
  c.fillRect(x, y, w, h)
}
function tracePath(v) {
  c.beginPath()
  c.moveTo(v[0], v[1])
  for (let i = 2; i < v.length; i += 2) c.lineTo(v[i], v[i + 1])
}
function shape(v, k) {
  tracePath(v)
  c.closePath()
  c.fillStyle = k
  c.fill()
}
function stroke(v, k, l = 1) {
  tracePath(v)
  c.lineWidth = l
  c.strokeStyle = k
  c.stroke()
}
function bevel(x, y, w, h, d, k) {
  let r = x + w,
    b = y + h
  shape([x + d, y, r - d, y, r, y + d, r, b - d, r - d, b, x + d, b, x, b - d, x, y + d], k)
}
function grad(x, y, a, b, ...stops) {
  const z = c.createLinearGradient(x, y, a, b)
  stops.forEach((k, i) => {
    if (Array.isArray(k)) z.addColorStop(...k)
    else z.addColorStop(i / (stops.length - 1), k)
  })
  return z
}
const vert = (y, h, ...k) => grad(0, y, 0, y + h, ...k),
  hor = (x, w, ...k) => grad(x, 0, x + w, 0, ...k)
function halo(x, y, w, h, col, a) {
  c.save()
  c.translate(x, y)
  c.scale(w, h)
  const k = c.createRadialGradient(0, 0, 0, 0, 0, 1)
  k.addColorStop(0, color(col, a))
  k.addColorStop(1, color(col, 0))
  box(-1, -1, 2, 2, k)
  c.restore()
}
function print(
  str,
  x,
  y,
  size,
  fill,
  fn = 'text',
  weight = 500,
  align = 'left',
  space = 0,
  limit = Infinity,
) {
  c.save()
  c.translate(x, y)
  c.fillStyle = fill
  c.font = weight + ' ' + size * unit + 'px ' + fonts[fn]
  c.textAlign = align
  c.textBaseline = 'middle'
  c.scale(1 / unit, 1 / unit)
  if (space) c.letterSpacing = space * unit + 'px'
  const m = c.measureText(str),
    ww = m.width / unit,
    scale = Math.min(limit / ww, 1)
  if (scale < 1) c.scale(scale, 1)
  const off = (m.actualBoundingBoxAscent - m.actualBoundingBoxDescent) * 0.5
  c.fillText(str, 0, off)
  c.restore()
  return ww * scale
}

const stars = layer(472 * 3, 45 * 3)
function singularity() {
  const ctx = stars.getContext('2d'),
    w = stars.width,
    h = stars.height,
    rnd = randGen(617),
    im = ctx.createImageData(w, h),
    buf = im.data
  const noise = Array.from({ length: 256 * 256 }, rnd),
    at = (x, y) => noise[(x & 255) + ((y & 255) << 8)]
  function interp(x, y) {
    let i = Math.floor(x),
      j = Math.floor(y)
    x -= i
    y -= j
    return (
      ((1 - x) * at(i, j) + x * at(i + 1, j)) * (1 - y) + ((1 - x) * at(i, j + 1) + x * at(i + 1, j + 1)) * y
    )
  }
  function dust(x, y) {
    return (
      0.44 * interp(x * 0.12, y * 0.12) +
      0.27 * interp(x * 0.28, y * 0.28) +
      0.15 * interp(x * 0.72, y * 0.72) +
      0.09 * interp(x * 1.4, y * 1.4) +
      0.05 * rnd()
    )
  }
  for (let v = 0; v < h; v++)
    for (let u = 0; u < w; u++) {
      let i = (v * w + u) * 4,
        X = u / 3 - 235,
        Y = v / 3 - 22.4,
        x = X * 0.986 - Y * 0.167,
        y = Y * 0.986 + X * 0.167,
        R = 12.4,
        r = Math.hypot(x, y),
        angle = Math.atan2(y, x)
      let off = dust(x * 0.4, y * 0.86),
        n = dust(x * 0.65 + off * 8, y * 1.25 + off * 7)
      let amount = 0.44 * g(X / 90) * g((Y + X * 0.095 + 8 * (n - 0.4)) / 15) * (Math.pow(2 * n, 3.8) + 0.38)
      let mix = 0.5 + 0.48 * Math.sin(x / 19 + y / 12 + off * 4.1),
        focus = g(X / 93)
      let rgb = [11, 23, 38].map(
        (m, k) =>
          m +
          [8, 11, 17][k] * (1 - v / h) +
          [10, 21, 35][k] * focus +
          amount * ([8, 52, 108][k] * (1 - mix) + [86, 33, 119][k] * mix),
      )
      let tint = clamp(0.45 + x / 44 + 0.14 * Math.sin(angle * 3))
      const beam = (b, t = tint) => {
        let cold = [44, 200, 255],
          warm = [174, 116, 255]
        for (let k = 0; k < 3; k++) rgb[k] += b * (warm[k] * t + cold[k] * (1 - t)) + Math.pow(b, 2) * 46
      }
      const len = Math.abs(x),
        phase = x / 2 + y * 12 + off * 3,
        swirl = Math.sin(r * 9 + angle * 3 + off * 3) * 0.12 + 0.95
      if (r > R * 0.965) {
        beam(0.64 * g((r - R) / 4) * swirl + 0.46 * g((r - R) / 1.05) + 1.37 * g((r - R) / 0.36))
        beam(
          0.35 * g((r - R * 1.13) / 0.5) + 0.22 * g((r - R * 1.32) / 0.24) + 0.13 * g((r - R * 1.46) / 0.24),
        )
        let back = Math.hypot(x, y * 6)
        beam(g((back - 22) / 8) * 0.58 * (0.8 + 0.26 * Math.sin(back * 1.4 + angle + off * 3.5)))
      } else {
        rgb = [3.5, 6.5, 17]
        beam(0.34 * Math.pow(r / R, 10) + 0.59 * g((r - R * 0.97) / 0.55))
      }
      let bow = Math.sqrt(Math.max(0, 1 - (x * x) / 740)),
        axis = y - bow * 1.85
      let speed = (1 + Math.sin(phase + Math.sin(x / 2)) * 0.13) * g(x / 54)
      let strength = g(axis / 1.08) * 1.5 + g(axis / 0.33) * 1.33 + g(axis / 2.95) * 0.36
      beam(strength * speed + 0.32 * g(axis / 5) * g(x / 88) * (0.25 + off))
      for (let j = 0; j < 4; j++) {
        let phaseX = 0.003 * (j + 1) * x,
          dist = 1.2 + j * 1.14 + bow * 2.44
        let v = axis - dist * (1 + Math.sin(phaseX) * 0.27) + 0.00048 * x * x
        beam((0.7 - j * 0.125) * g(v / (0.27 + j * 0.02)) * g(x / 37))
      }
      let alpha = g(X / 126),
        grain = (rnd() - 0.5) * 4.5
      for (let k = 0; k < 3; k++) buf[i + k] = rgb[k] + grain
      buf[i + 3] = 255
    }
  ctx.putImageData(im, 0, 0)
  ctx.save()
  for (let j = 0; j < 510; j++) {
    let x = Math.floor((rnd() - 0.5) * 990 + w / 2),
      y = Math.floor(rnd() * h),
      a = g((x - w / 2) / 430) * (0.26 + 0.72 * rnd())
    if (Math.hypot(x - w / 2, y - h / 2) < 39) continue
    ctx.fillStyle = 'rgba(197,231,255,' + a + ')'
    let z = rnd() > 0.65 ? 2 : 1
    ctx.fillRect(x, y, z, z)
    if (rnd() > 0.95) {
      ctx.fillRect(x - 3, y, 8, 1)
      ctx.fillRect(x, y - 3, 1, 8)
      ctx.fillRect(x - 1, y - 1, 3, 3)
    }
  }
  ctx.restore()
}

function screw(x, y) {
  bevel(x - 2.5, y - 2.2, 5, 5, 1, '#92aabc')
  bevel(x - 2.5, y - 2.8, 5, 5, 1, '#142335')
  bevel(x - 1.85, y - 2.1, 3.7, 3.7, 0.55, '#70889e')
  stroke([x - 1.25, y + 0.9, x + 1.1, y - 1.38], '#203248', 0.78)
}
function casing() {
  c.save()
  bevel(-0.7, -0.7, W + 1.4, H + 2.5, 9.8, '#070d16')
  c.restore()
  const layers = [
    [0, 9, ['#d8edf5', '#778ea1', '#94a9b7', '#3c5366']],
    [1, 8, ['#98b1c4', '#586e83', '#708ca1', '#51667a']],
    [2.3, 7, ['#516a80', '#35495e', '#2e4155', '#233548']],
    [4, 5.4, ['#8fa8ba', '#50677a', '#52677a', '#7e96a6']],
    [4.8, 5, ['#52687b', '#304459', '#374c60', '#30445a']],
    [6.6, 3.6, ['#0d1a2c', '#0a1929', '#0c1a2c', '#a9bdca']],
    [7.6, 3.2, ['#101c2b', '#0b1623', '#091422', '#0f1d2d']],
  ]
  for (let [off, cut, cols] of layers)
    bevel(off, off, W - 2 * off, H - 2 * off, cut, vert(off, H - 2 * off, ...cols))
  for (let i = 0; i < 4; i++) {
    c.save()
    if (i & 1) {
      c.translate(W, 0)
      c.scale(-1, 1)
    }
    if (i & 2) {
      c.translate(0, H)
      c.scale(1, -1)
    }
    shape([0.4, 9, 9, 0.4, 53, 0.4, 47, 6.8, 12, 6.8, 6.8, 12, 6.8, 37, 0.4, 43], '#22374a')
    shape(
      [0.5, 9, 9, 0.5, 51, 0.5, 46, 5.5, 11.5, 5.5, 5.5, 11.5, 5.5, 36, 0.5, 41],
      vert(0, 31, '#b0c7d6', '#7690a6', '#456076'),
    )
    stroke([0.65, 22, 0.65, 9.5, 9.5, 0.65, 49, 0.65], '#e4f3f8', 0.65)
    for (let j = 0; j < 5; j++) {
      let a = 20 + j * 4
      stroke([a, 4.5, a + 2.3, 1.8], '#415972', 1.75)
    }
    screw(7, 7)
    for (let j = 0; j < 2; j++) {
      let a = 50 + 5 * j
      stroke([a, 5.5, a + 4, 1.55], '#263748', 1.8)
    }
    let y = 60
    bevel(1.2, y, 4.25, 36, 1, '#172738')
    box(2.1, y + 2, 2.4, 32, '#2d8aa7')
    box(2.6, y + 2, 1.2, 32, '#8cf6ff')
    box(1.7, y + 11, 3.5, 1.6, '#223849')
    box(1.7, y + 23, 3.5, 1.6, '#223849')
    for (let j = 0; j < 5; j++) {
      let y = 116 + j * 5
      box(2, y, 2.7, 2, '#1a2b3e')
      box(2, y + 2, 2.7, 0.65, '#61819a')
    }
    c.restore()
  }
  for (let y of [0, H]) {
    c.save()
    c.translate(244, y)
    if (y) c.scale(1, -1)
    shape([-52, 0.4, -45, 6.5, 45, 6.5, 52, 0.4], '#253a51')
    shape([-48, 1, -44, 5.6, 44, 5.6, 48, 1], '#0c1929')
    shape(
      [-39, 2.1, -37, 4.2, 37, 4.2, 39, 2.1],
      hor(-39, 78, '#438eba', '#7ef9ff', '#d0feff', '#82f4ff', '#428cb5'),
    )
    for (let j of [-1, 1])
      for (let i = 0; i < 3; i++) {
        let x = j * (56 + i * 4)
        stroke([x, 1.9, x - 2.3 * j, 4.8], '#0c1d2a', 1.7)
      }
    c.restore()
  }
}
function atom(cx, cy) {
  c.save()
  c.translate(cx, cy)
  halo(0, 0, 20, 20, '#47bcff', 0.23)
  for (let j = 0; j < 3; j++) {
    c.save()
    c.rotate((j * Math.PI) / 3 - 0.12)
    const strokeColor = ['#9bddff', '#abafff', '#67fff4'][j]
    c.beginPath()
    c.ellipse(0, 0, 14.8, 5.05, 0, 0, TAU)
    c.lineWidth = 1.08
    c.strokeStyle = strokeColor
    c.stroke()
    c.fillStyle = '#fff'
    c.beginPath()
    c.arc(j === 2 ? -14.4 : 14.4, 0, 1.5, 0, TAU)
    c.fill()
    c.restore()
  }
  halo(0, 0, 6, 6, '#00e4ff', 0.95)
  bevel(-2.4, -2.4, 4.8, 4.8, 1.3, '#85f6ff')
  box(-1.3, -1.4, 2.2, 2.1, '#fff')
  c.restore()
}
function io(x, y, output, english) {
  let col = output ? '#c9adff' : '#70edda'
  c.save()
  c.translate(x, y)
  halo(0, 0, 16, 15, col, 0.105)
  c.save()
  if (output) {
    c.translate(0, -2)
    c.scale(1, -1)
  }
  shape([-1, -8, 1, -8, 1, -2, 4.8, -2, 0, 3, -4.8, -2, -1, -2], col)
  c.restore()
  stroke([-6, 2, -6, 6, 6, 6, 6, 2], col, 1.65)
  print(
    english ? (output ? 'Output' : 'Input') : output ? '输出仓' : '输入仓',
    11,
    -4.65,
    8.55,
    '#ebf4ff',
    'text',
    600,
    'left',
    0,
    27,
  )
  print(english ? 'Bound' : '已绑定', 11, 6.35, 6.35, '#9cb4c9', 'text', 500, 'left', english ? 0.5 : 1.7)
  c.restore()
}

function header(english) {
  c.save()
  bevel(8.2, 8.1, 471.6, 45, 3, '#162539')
  c.clip()
  c.imageSmoothingEnabled = true
  c.drawImage(stars, 8, 8, 472, 45)
  box(8, 8, 472, 45, hor(8, 472, '#0d2133ab', '#0d213300', '#0d213300', '#0d2133cb'))
  atom(33, 30.4)
  const title = english ? 'Beam Void Storage' : '束流虚空存储器'
  for (const off of [1, 0])
    print(
      title,
      56,
      24.8 + off,
      13.2,
      off ? '#030a12' : '#f5fbff',
      english ? 'en' : 'title',
      700,
      'left',
      english ? 0.2 : 1.15,
      132,
    )
  print(
    english ? 'ELINAR CURIOS' : 'BEAM VOID STORAGE',
    56.55,
    39.55,
    6.3,
    '#8edce8',
    'en',
    600,
    'left',
    1.64,
  )
  io(313, 30.3, false, english)
  box(389, 22, 0.6, 16.5, '#4e6379')
  io(404.5, 30.3, true, english)
  c.restore()
}
function row(x, y, index) {
  const p = particles[order[index]]
  c.save()
  c.translate(x, y)
  box(
    0,
    0,
    CW,
    CH - 1,
    vert(0, CH - 1, index % 6 < 3 ? '#203449' : '#1d3044', index % 6 < 3 ? '#182839' : '#162636'),
  )
  box(0, 0, CW, 0.52, '#3c5167')
  box(0.25, CH - 1.25, CW - 0.5, 0.4, '#0b1623')
  bevel(5, 3.55, 23.5, 23.5, 3.5, '#425b71')
  bevel(5, 3.15, 23.5, 23.1, 3.5, '#081523')
  bevel(6, 4.15, 21.5, 21.5, 2.8, '#101e30')
  halo(16.75, 14.9, 12, 12, p.ink, 0.26)
  const nameWidth = print(p.name, 33, 8.7, 8.85, '#ecf3fb', 'text', 600)
  let markW = 0
  if (p.sym.startsWith('ν')) {
    markW = print(p.sym[1], 148, 11.95, 7.2, '#aac2d9', 'symbol', 400, 'right')
    markW += print('ν', 147.7 - markW, 7.35, 10, '#aac2d9', 'symbol', 400, 'right') + 0.3
  } else markW = print(p.sym, 148, 8.55, 10, '#aac2d9', 'symbol', 400, 'right', 0, 20)
  const englishX = 37.2 + nameWidth
  print(p.en, englishX, 9.25, 6.7, '#99b3cd', 'en', 500, 'left', 0.04, CW - 11 - markW - englishX)
  c.restore()
}
function strip(english) {
  const y = 286.95
  box(8.5, 275.2, W - 17, 22.9, vert(275.2, 22.9, '#22394e', '#1c3045'))
  box(8.5, 275.2, W - 17, 0.62, '#57748c')
  box(8.5, 298.4, W - 17, 21.3, vert(298.4, 21.3, '#15263a', '#111f31'))
  box(8.5, 298.4, W - 17, 0.5, '#3e526b')
  for (let j = 0; j < 3; j++) {
    const x = 22,
      t = y - 3.25 + 3.4 * j
    shape(
      [x - 6, t - 1, x, t + 1.1, x + 6, t - 1, x + 6, t + 1, x, t + 3.3, x - 6, t + 1],
      ['#91ecff', '#68c3dc', '#5897b4'][j],
    )
  }
  shape([16, y - 5.3, 22, y - 7.2, 28, y - 5.3, 22, y - 3.25], '#b6f7ff')
  print(english ? 'Total' : '总库存', 33.5, y, 8.6, '#dceafa', 'text', 600)
  for (const x of [209, 286]) box(x, y - 5, 0.55, 10, '#496079')
  print(english ? 'Types' : '存储', english ? 215 : 219, y, 7.85, '#cbdeef', 'text', 500, 'left', 0, 22)
  if (!english) print('种', 269.1, y, 7.85, '#d8e3f0', 'text', 500)
  print(english ? 'Usage' : '占用率', 295, y, 7.8, '#cfdfef', 'text', 500, 'left', 0, 26)
  const yy = 309
  if (english) {
    print('Data Stick', 34, yy, 7.8, '#d5e5f2')
    print('Left-click storage', 79, yy, 7.8, '#76e4f4', 'text', 600)
    print('→', 151, yy, 8, '#88afcc')
    print('Right-click a hatch to bind', 164, yy, 7.8, '#76e4f4', 'text', 600, 'left', 0, 91)
  } else {
    print('手持闪存', 34, yy, 7.85, '#d5e5f2')
    print('左键', 74.5, yy, 7.85, '#76e4f4', 'text', 700)
    print('存储器', 93, yy, 7.85, '#d5e5f2')
    stroke([123, yy, 133, yy], '#6b8da8', 1.15)
    stroke([129.4, yy - 3.3, 133, yy, 129.4, yy + 3.3], '#88afcc', 1.15)
    print('右键', 140.5, yy, 7.85, '#76e4f4', 'text', 700)
    print('输入仓或输出仓完成绑定', 159, yy, 7.85, '#d5e5f2')
  }
}
function hoverStrip(english, y) {
  box(9, y, 470, 20, vert(y, 20, '#15263a', '#111f31'))
  for (const x of [92, 250, 338]) box(x, y + 5.6, 0.6, 8.8, '#43647c')
  const label = (str, x, w) => print(str, x, y + 10, 7.85, '#c2d4e9', 'text', 500, 'left', 0, w)
  label(english ? 'Room' : '可存入', 101, 26)
  label(english ? 'Charge' : '电荷', 257, 28)
  label('e', 300, 10)
  label(english ? 'Rest mass' : '静质量', 345, 31)
  label('MeV/c²', 417, 48)
  particles.forEach((p, id) => {
    print(
      english ? p.en : p.name,
      70 * (id % 7) + 2,
      (english ? 510 : 468) + 14 * Math.floor(id / 7) + 7,
      8.2,
      '#eff7ff',
      'text',
      600,
      'left',
      0,
      51,
    )
  })
  print(english ? 'Free' : '剩余容量', english ? 91.5 : 43.5, 590, 7.85, '#bccfe2', 'text', 500, 'right')
}

singularity()
c.save()
box(0, 0, 488, 328, '#00000000')
c.beginPath()
c.rect(0, 0, 488, 328)
c.clip()
casing()
header(false)
box(8.2, 52.6, 471.6, 0.7, hor(8, 472, '#456781', '#6eaed2', '#93eefc', '#7590c6', '#46627e'))
box(8.2, 53.4, 471.6, 0.8, '#030b17')
order.forEach((_, i) => row(10 + (i % 3) * 157, 57 + Math.floor(i / 3) * 31, i))
strip(false)
c.restore()
c.save()
c.translate(0, 322)
header(true)
c.restore()
c.save()
c.translate(0, 100)
strip(true)
c.restore()
hoverStrip(false, 422)
hoverStrip(true, 444)
// Numbers are a small fixed alphabet with a common baseline. Do not centre the commas vertically.
c.font = '600 ' + 16 * unit + 'px ' + fonts.n
c.textAlign = 'center'
c.textBaseline = 'alphabetic'
c.fillStyle = '#fff'
const baseline = 564 + c.measureText('0').actualBoundingBoxAscent / (2 * unit)
for (const [i, ch] of [...'0123456789,.%/+-<'].entries()) {
  c.save()
  c.translate(6 + i * 12, baseline)
  c.scale(1 / unit, 1 / unit)
  c.fillText(ch, 0, 0)
  c.restore()
}
box(218, 560, 6, 6, '#ffffff')
box(256, 554, 154, 30, vert(554, 30, '#192a3a', '#132232'))
for (let j = 0; j < 15; j++) stroke([273 + j * 8, 574, 279 + j * 8, 564], '#31475a', 1.6)
fs.writeFileSync(path.join(assets, 'textures/gui/beam_void.png'), atlas.toBuffer('image/png'))
