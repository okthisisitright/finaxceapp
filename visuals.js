const paths = {
  brand: 'M3 18 8 6l4 8 4-8 5 12M5.4 13.3h13.2',
  overview: 'M4 11.5 12 4l8 7.5M6.5 10v9.5h4v-5h3v5h4V10',
  transactions: 'M5 8h14m-4-4 4 4-4 4M19 16H5m4-4-4 4 4 4',
  pie: 'M12 3.5v8.5h8.5A8.5 8.5 0 0 0 12 3.5ZM8.5 4.3A8.5 8.5 0 1 0 19.7 15H8.5Z',
  wallet: 'M19 8V6.5A1.5 1.5 0 0 0 17.5 5h-12A2.5 2.5 0 0 0 3 7.5v9A2.5 2.5 0 0 0 5.5 19H19a2 2 0 0 0 2-2v-6a2 2 0 0 0-2-2H5.5a2 2 0 0 1 0-4m15.5 7h-5a2 2 0 0 0 0 4h5m-4.5-2h.1',
  calendar: 'M7 3v4m10-4v4M4 10h16M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z',
  chevronDown: 'm7 9 5 5 5-5',
  chevronRight: 'm9 7 5 5-5 5',
  plus: 'M12 5v14M5 12h14',
  eye: 'M2.5 12s3-5.5 9.5-5.5 9.5 5.5 9.5 5.5-3 5.5-9.5 5.5S2.5 12 2.5 12Zm12.2 0a2.7 2.7 0 1 1-5.4 0 2.7 2.7 0 1 1 5.4 0Z',
  eyeOff: 'm4 4 16 16M10 6.7a10 10 0 0 1 2-.2c6.5 0 9.5 5.5 9.5 5.5a13 13 0 0 1-2.4 2.8M6.3 8.1A14 14 0 0 0 2.5 12s3 5.5 9.5 5.5a10 10 0 0 0 3.4-.6',
  trend: 'm4 16 6-6 4 3 6-7m-5 0h5v5',
  trendDown: 'm4 8 6 6 4-3 6 7m-5 0h5v-5',
  arrowDownLeft: 'M18 6 6 18m0-8v8h8',
  arrowUpRight: 'M6 18 18 6m-8 0h8v8',
  home: 'M4 11.5 12 4l8 7.5M6.5 10v9.5h4v-5h3v5h4V10',
  basket: 'M4 10h16l-2 9H6Zm4 0 3-5m5 5-3-5m-3 8v3m4-3v3',
  bag: 'M5.5 8h13L20 20H4L5.5 8ZM9 9V6a3 3 0 0 1 6 0v3',
  car: 'M5 16v2m14-2v2M6 10l2-5h8l2 5m-13 0h14l1 3v3H4v-3Zm2 3h2m6 0h2',
  play: 'M9 6.5 18 12l-9 5.5Z',
  dots: 'M5.5 12h.1m6.4 0h.1m6.4 0h.1',
  briefcase: 'M8 8V5h8v3M5 8h14a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1Zm-1 5h16m-9-1v2h2v-2',
  safe: 'M6 8a7 7 0 0 1 9.5-3.4L18 3v4l2 2h2v5h-2.5l-2 3v3h-3v-2h-5v2h-3v-3a5.8 5.8 0 0 1-2-4H2m13-3h.1M9 8h3',
  cash: 'M3 7h18v10H3Zm3 3v4m12-4v4m-4-2a2 2 0 1 1-4 0 2 2 0 1 1 4 0Z',
  search: 'M16.4 10.5a5.9 5.9 0 1 1-11.8 0 5.9 5.9 0 1 1 11.8 0Zm-1.5 4.4 4.4 4.4',
  close: 'm6 6 12 12M18 6 6 18',
  edit: 'm14 6 4 4M5 19l4-.7L20 7.2 16.8 4 5.7 15 5 19Z',
  alert: 'M12 8v5m0 3h.1m8.5-4a8.6 8.6 0 1 1-17.2 0 8.6 8.6 0 1 1 17.2 0Z',
}

export function paintIcons(root = document) {
  for (const element of root.querySelectorAll('[data-icon]')) {
    const name = element.dataset.icon
    const color = getComputedStyle(element).color
    const key = name + color
    if (element.dataset.drawn === key) continue
    const path = paths[name]
    if (!path) continue
    const canvas = document.createElement('canvas')
    canvas.width = canvas.height = 48
    const ctx = canvas.getContext('2d')
    ctx.scale(2, 2)
    ctx.strokeStyle = color
    ctx.lineWidth = name === 'brand' ? 1.9 : 1.65
    ctx.lineCap = 'round'
    ctx.lineJoin = 'round'
    ctx.stroke(new Path2D(path))
    element.setAttribute('aria-hidden', 'true')
    element.dataset.drawn = key
    element.replaceChildren(canvas)
  }
}

function setupCanvas(canvas) {
  const { width, height } = canvas.getBoundingClientRect()
  if (!width || !height) return null
  const ratio = Math.min(window.devicePixelRatio || 1, 3)
  canvas.width = Math.round(width * ratio)
  canvas.height = Math.round(height * ratio)
  const ctx = canvas.getContext('2d')
  ctx.scale(ratio, ratio)
  return { ctx, width, height }
}

export function paintBalanceArt(canvas) {
  const frame = setupCanvas(canvas)
  if (!frame) return
  const { ctx, width, height } = frame
  ctx.lineWidth = 0.9
  const centerX = width * 0.76
  const centerY = height * 0.55
  const scale = Math.min(width * 0.43, height * 0.75)
  const shine = ctx.createLinearGradient(width * 0.18, height * 0.25, width, height * 0.75)
  shine.addColorStop(0, 'rgba(204, 255, 134, 0)')
  shine.addColorStop(0.36, 'rgba(179, 239, 112, .25)')
  shine.addColorStop(0.73, 'rgba(185, 242, 112, .72)')
  shine.addColorStop(1, 'rgba(132, 203, 124, .24)')
  ctx.strokeStyle = shine

  for (let ring = 0; ring < 36; ring += 1) {
    const ratio = ring / 35
    ctx.beginPath()
    for (let step = 0; step <= 180; step += 1) {
      const angle = (step / 180) * Math.PI * 2
      const radius = scale * (0.33 + ratio * 0.7)
      const ripple = 1 + 0.18 * Math.sin(angle * 3 + ratio * 2.2)
      const x = centerX + Math.cos(angle) * radius * ripple + ratio * width * 0.12
      const y = centerY + Math.sin(angle) * radius * ripple * 0.72 - Math.cos(angle) * radius * 0.25
      if (step === 0) ctx.moveTo(x, y)
      else ctx.lineTo(x, y)
    }
    ctx.closePath()
    ctx.stroke()
  }
}

function traceCurve(ctx, points) {
  ctx.moveTo(points[0].x, points[0].y)
  for (let index = 1; index < points.length; index += 1) {
    const previous = points[index - 1]
    const next = points[index]
    const middle = (previous.x + next.x) / 2
    ctx.bezierCurveTo(middle, previous.y, middle, next.y, next.x, next.y)
  }
}

export function paintFlow(canvas, series, focusIndex = -1) {
  const frame = setupCanvas(canvas)
  if (!frame) return null
  const { ctx, width, height } = frame
  const left = 43
  const right = width - 10
  const top = 15
  const bottom = height - 29
  const max = Math.max(10000, ...series.flatMap(point => [point.income, point.expense]))
  const stepMagnitude = 10 ** Math.floor(Math.log10(max / 4))
  const step = Math.ceil(max / 4 / stepMagnitude) * stepMagnitude
  const ceiling = step * 4
  ctx.font = '12px system-ui, sans-serif'
  ctx.textBaseline = 'middle'
  ctx.fillStyle = '#a2ad9e'
  ctx.lineWidth = 1

  for (let row = 0; row <= 4; row += 1) {
    const amount = (ceiling - row * step) / 100
    const wrappedY = top + ((bottom - top) * row) / 4
    ctx.fillText(amount >= 1000 ? '$' + Number((amount / 1000).toFixed(1)) + 'k' : '$' + amount, 0, wrappedY)
    ctx.beginPath()
    ctx.strokeStyle = '#354135'
    ctx.setLineDash(row === 4 ? [] : [3, 4])
    ctx.moveTo(left, wrappedY)
    ctx.lineTo(right, wrappedY)
    ctx.stroke()
  }
  ctx.setLineDash([])

  const xPositions = series.map((_, index) => {
    if (series.length === 1) return (left + right) / 2
    return left + 3 + ((right - left - 6) * index) / (series.length - 1)
  })
  const labels = width < 390 && series.length > 4 ? [0, 2, 4, series.length - 1] : series.map((_, index) => index)
  for (const index of new Set(labels)) {
    if (!series[index]) continue
    const label = series[index].label
    const widthOfLabel = ctx.measureText(label).width
    const x = Math.max(left, Math.min(right - widthOfLabel, xPositions[index] - widthOfLabel / 2))
    ctx.fillText(label, x, height - 9)
  }

  for (const { key, color } of [{ key: 'expense', color: '#7ac6a5' }, { key: 'income', color: '#d7f88b' }]) {
    const points = series.map((point, index) => ({
      x: xPositions[index],
      y: bottom - ((bottom - top) * point[key]) / ceiling,
    }))
    if (key === 'income' && points.length > 1) {
      const fill = ctx.createLinearGradient(0, top, 0, bottom)
      fill.addColorStop(0, 'rgba(215, 248, 139, .15)')
      fill.addColorStop(1, 'rgba(215, 248, 139, 0)')
      ctx.beginPath()
      traceCurve(ctx, points)
      ctx.lineTo(points.at(-1).x, bottom)
      ctx.lineTo(points[0].x, bottom)
      ctx.closePath()
      ctx.fillStyle = fill
      ctx.fill()
    }
    ctx.beginPath()
    traceCurve(ctx, points)
    ctx.strokeStyle = color
    ctx.lineWidth = 2.2
    ctx.stroke()
    if (points.length === 1 || focusIndex >= 0) {
      const point = points[Math.max(0, focusIndex)]
      ctx.beginPath()
      ctx.arc(point.x, point.y, 4, 0, Math.PI * 2)
      ctx.fillStyle = color
      ctx.fill()
    }
  }
  return xPositions
}
