(function (g) {
  'use strict';

  const clamp = (value, lower, upper) => Math.max(lower, Math.min(upper, value));
  const smooth = value => {
    const t = clamp(value, 0, 1);
    return t * t * (3 - 2 * t);
  };

  function bounds(from, to) {
    return [
      Math.floor(Math.min(from[0], to[0])),
      Math.floor(Math.min(from[1], to[1])),
      Math.ceil(Math.max(from[0], to[0])),
      Math.ceil(Math.max(from[1], to[1]))
    ];
  }

  // Rasterize a capsule around each stroke segment. Visit only the part of each
  // scanline near the segment, even for long diagonal pointer moves.
  function paintSegment(mask, w, h, from, to, radius, inner) {
    const [x0, y0] = from;
    const [x1, y1] = to;
    const dx = x1 - x0, dy = y1 - y0;
    const lengthSquared = dx * dx + dy * dy;
    const radiusSquared = radius * radius;
    const innerSquared = inner * inner;
    const minY = Math.max(0, Math.floor(Math.min(y0, y1) - radius));
    const maxY = Math.min(h, Math.ceil(Math.max(y0, y1) + radius));
    for (let y = minY; y < maxY; y++) {
      const py = y + 0.5 - y0;
      const atLow = dy ? clamp((py - radius) / dy, 0, 1) : 0;
      const atHigh = dy ? clamp((py + radius) / dy, 0, 1) : 1;
      const nearA = x0 + dx * atLow, nearB = x0 + dx * atHigh;
      const minX = Math.max(0, Math.floor(Math.min(nearA, nearB) - radius));
      const maxX = Math.min(w, Math.ceil(Math.max(nearA, nearB) + radius));
      const row = y * w;
      for (let x = minX; x < maxX; x++) {
        const i = row + x;
        if (mask[i] === 255) continue;
        const px = x + 0.5 - x0;
        const t = lengthSquared ? clamp((px * dx + py * dy) / lengthSquared, 0, 1) : 0;
        const ex = px - t * dx, ey = py - t * dy;
        const distanceSquared = ex * ex + ey * ey;
        if (distanceSquared >= radiusSquared) continue;
        const alpha = distanceSquared <= innerSquared
          ? 255 : Math.round(255 * smooth((radius - Math.sqrt(distanceSquared)) / (radius - inner)));
        if (alpha > mask[i]) mask[i] = alpha;
      }
    }
  }

  function brush(w, h, points, options) {
    const mask = new Uint8Array(w * h);
    if (!points.length) return mask;
    const size = Number(options.size);
    const radius = clamp(size > 0 ? size / 2 : 24, 0.5, 2048);
    const hardnessValue = Number(options.hardness ?? 0.65);
    const hardness = clamp(Number.isFinite(hardnessValue) ? (hardnessValue > 1 ? hardnessValue / 100 : hardnessValue) : 0.65, 0, 1);
    const inner = Math.min(radius * hardness, Math.max(0, radius - 0.75));
    for (let i = 0; i < points.length; i++) {
      paintSegment(mask, w, h, points[Math.max(0, i - 1)], points[i], radius, inner);
    }
    return mask;
  }

  function linear(w, h, from, to) {
    const mask = new Uint8Array(w * h);
    const dx = to[0] - from[0], dy = to[1] - from[1];
    const scale = dx * dx + dy * dy;
    if (scale < 0.01) return mask;
    const step = dx / scale;
    for (let y = 0; y < h; y++) {
      let t = ((0.5 - from[0]) * dx + (y + 0.5 - from[1]) * dy) / scale;
      for (let x = 0; x < w; x++, t += step) mask[y * w + x] = Math.round(255 * (1 - smooth(t)));
    }
    return mask;
  }

  function radial(w, h, from, to) {
    const mask = new Uint8Array(w * h);
    const cx = (from[0] + to[0]) / 2, cy = (from[1] + to[1]) / 2;
    const rx = Math.abs(to[0] - from[0]) / 2, ry = Math.abs(to[1] - from[1]) / 2;
    if (!rx || !ry) return mask;
    const [x0, y0, x1, y1] = bounds(from, to);
    for (let y = Math.max(0, y0); y < Math.min(h, y1); y++) {
      const dy = (y + 0.5 - cy) / ry;
      for (let x = Math.max(0, x0); x < Math.min(w, x1); x++) {
        const dx = (x + 0.5 - cx) / rx;
        const distance = Math.sqrt(dx * dx + dy * dy);
        mask[y * w + x] = Math.round(255 * (1 - smooth((distance - 0.48) / 0.52)));
      }
    }
    return mask;
  }

  const luma = (data, at) => data[at] * 0.2126 + data[at + 1] * 0.7152 + data[at + 2] * 0.0722;

  function tonalMask(w, h, point, options, byColor) {
    const mask = new Uint8Array(w * h);
    const image = options.imageData;
    const hasRange = !byColor && Number.isFinite(options.min) && Number.isFinite(options.max);
    if (!image || !image.width || !image.height || image.data.length < 4 * image.width * image.height || (!point && !hasRange)) return mask;
    const iw = image.width, ih = image.height, { data } = image;
    const horizontal = iw / w, vertical = ih / h;
    let sample = 0;
    if (!hasRange) {
      if (point[0] < 0 || point[0] >= w || point[1] < 0 || point[1] >= h) return mask;
      sample = (Math.floor(point[1] * vertical) * iw + Math.floor(point[0] * horizontal)) * 4;
      if (data[sample + 3] === 0) return mask;
    }
    const defaultTolerance = byColor ? 40 : 48;
    const tolerance = clamp(Number.isFinite(options.tolerance) ? options.tolerance : defaultTolerance, 0, 255);
    const low = hasRange ? clamp(Math.min(options.min, options.max), 0, 255) : luma(data, sample);
    const high = hasRange ? clamp(Math.max(options.min, options.max), 0, 255) : low;
    const feather = hasRange ? Math.max(1, tolerance) : Math.max(1, tolerance * 0.45);
    const solid = hasRange ? 0 : tolerance * 0.55;
    const sr = data[sample], sg = data[sample + 1], sb = data[sample + 2];
    for (let y = 0; y < h; y++) {
      const sourceRow = Math.min(ih - 1, Math.floor((y + 0.5) * vertical)) * iw;
      const row = y * w;
      for (let x = 0; x < w; x++) {
        const at = (sourceRow + Math.min(iw - 1, Math.floor((x + 0.5) * horizontal))) * 4;
        const alpha = data[at + 3];
        if (!alpha) continue;
        let distance;
        if (byColor) {
          distance = Math.max(Math.abs(sr - data[at]), Math.abs(sg - data[at + 1]), Math.abs(sb - data[at + 2]));
        } else {
          const luminance = luma(data, at);
          distance = Math.max(low - luminance, luminance - high, 0);
        }
        if (distance < solid + feather) mask[row + x] = Math.round(alpha * (1 - smooth((distance - solid) / feather)));
      }
    }
    return mask;
  }

  function build(tool, w, h, points = [], options = {}) {
    if (!Number.isInteger(w) || !Number.isInteger(h) || w < 1 || h < 1) return new Uint8Array(0);
    const positions = points.filter(point => Number.isFinite(point?.[0]) && Number.isFinite(point?.[1]));
    const first = positions[0], last = positions[positions.length - 1];
    switch (tool) {
      case 'rect':
      case 'ellipse':
        if (!first || first[0] === last[0] || first[1] === last[1]) return new Uint8Array(w * h);
        return g.MTSelection[tool](w, h, ...bounds(first, last));
      case 'lasso': return g.MTSelection.polygon(w, h, positions);
      case 'brush': return brush(w, h, positions, options);
      case 'linear': return first ? linear(w, h, first, last) : new Uint8Array(w * h);
      case 'radial': return first ? radial(w, h, first, last) : new Uint8Array(w * h);
      case 'color': return tonalMask(w, h, last, options, true);
      case 'luminance': return tonalMask(w, h, last, options, false);
      default: return new Uint8Array(w * h);
    }
  }

  function combine(existing, next, operation = 'replace') {
    if (operation === 'replace') return next.slice();
    if (!existing || existing.length !== next.length) return operation === 'add' ? next.slice() : new Uint8Array(next.length);
    const mask = new Uint8Array(next.length);
    switch (operation) {
      case 'add':
        for (let i = 0; i < mask.length; i++) mask[i] = Math.max(existing[i], next[i]);
        return mask;
      case 'subtract':
        for (let i = 0; i < mask.length; i++) mask[i] = Math.round(existing[i] * (255 - next[i]) / 255);
        return mask;
      case 'intersect':
        for (let i = 0; i < mask.length; i++) mask[i] = Math.min(existing[i], next[i]);
        return mask;
      default: return next.slice();
    }
  }

  g.MTMaskShapes = { build, combine };
  if (typeof module !== 'undefined' && module.exports) module.exports = g.MTMaskShapes;
})(globalThis);
