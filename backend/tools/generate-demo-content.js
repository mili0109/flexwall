// Genera los fondos de demostración (obra original, CC0) dibujando SVG y montando los animados con ffmpeg.
// Uso: npm run demo-content   (requiere ffmpeg en el PATH)
import { execFileSync } from 'node:child_process';
import { mkdir, mkdtemp, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import sharp from 'sharp';

const out = path.resolve(import.meta.dirname, '../../demo-content/demo');
const TAU = Math.PI * 2;
let seed = 7;
const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const svg = (w, h, body) => Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}">${body}</svg>`);
const gradient = (id, stops, attrs = 'x1="0" y1="0" x2="0" y2="1"') =>
  `<linearGradient id="${id}" ${attrs}>${stops.map(([o, c]) => `<stop offset="${o}" stop-color="${c}"/>`).join('')}</linearGradient>`;

/** Silueta periódica en x: con frecuencias enteras y t de 0 a 1 el bucle no tiene salto. */
function wave(w, h, base, amps, t = 0, step = 12) {
  let d = `M0 ${h}`;
  for (let x = 0; x <= w; x += step) {
    const y = base + amps.reduce((s, [f, a, p, k = 0]) => s + Math.sin((x / w) * f * TAU + p + k * t * TAU) * a, 0);
    d += `L${x} ${y.toFixed(1)}`;
  }
  return `${d}L${w} ${h}Z`;
}

function moon() {
  const [w, h] = [1440, 1800];
  const stars = Array.from({ length: 170 }, () => `<circle cx="${rnd() * w}" cy="${rnd() * h * .75}" r="${.8 + rnd() * 2.2}" fill="#fff" opacity="${.3 + rnd() * .7}"/>`).join('');
  const hills = [['#3b2a78', 1240, 90], ['#281c57', 1390, 75], ['#160f36', 1530, 60], ['#080516', 1660, 45]]
    .map(([c, y, a], i) => `<path d="${wave(w, h, y, [[1, a, i * 1.7], [3, a * .45, i], [7, a * .16, i * 3]])}" fill="${c}"/>`).join('');
  return svg(w, h, `<defs>${gradient('sky', [[0, '#05030f'], [.55, '#1d1147'], [1, '#6b46b8']])}${gradient('m', [[0, '#f3d9ff'], [1, '#7a57d8']])}
    <radialGradient id="g"><stop offset=".45" stop-color="#b48bff" stop-opacity=".55"/><stop offset="1" stop-color="#b48bff" stop-opacity="0"/></radialGradient></defs>
    <rect width="${w}" height="${h}" fill="url(#sky)"/>${stars}<circle cx="720" cy="760" r="620" fill="url(#g)"/><circle cx="720" cy="760" r="330" fill="url(#m)"/>
    <g fill="#5f3fb5" opacity=".35"><ellipse cx="600" cy="620" rx="80" ry="52" transform="rotate(-28 600 620)"/><circle cx="860" cy="850" r="58"/><circle cx="760" cy="600" r="24"/><circle cx="640" cy="900" r="34"/></g>${hills}`);
}

function dunes() {
  const [w, h] = [1440, 1800];
  const layers = [['#f2a27a', 980], ['#dc7a63', 1120], ['#b4524f', 1270], ['#7c3344', 1430], ['#451f36', 1600]]
    .map(([c, y], i) => `<path d="${wave(w, h, y, [[1, 80 - i * 6, i * 2.1], [2, 34, i * 1.3]])}" fill="${c}"/>`).join('');
  return svg(w, h, `<defs>${gradient('s', [[0, '#40406f'], [.35, '#b9718a'], [.6, '#ffd3a1']])}</defs><rect width="${w}" height="${h}" fill="url(#s)"/>
    <circle cx="960" cy="760" r="150" fill="#fff1d6"/>${layers}`);
}

function grid(t) {
  const [w, h] = [1080, 1350];
  const horizon = 760;
  let lines = '';
  for (let i = -16; i <= 16; i++) lines += `<line x1="${540 + i * 22}" y1="${horizon}" x2="${540 + i * 260}" y2="${h}"/>`;
  for (let i = 0; i < 16; i++) {
    const y = horizon + (h - horizon) / (1 + (i + 1 - t) * .55) * 1.05;
    if (y > horizon + 4 && y <= h) lines += `<line x1="0" x2="${w}" y1="${y}" y2="${y}" opacity="${Math.min(1, (y - horizon) / 160)}"/>`;
  }
  const bars = Array.from({ length: 7 }, (_, i) => `<rect x="240" width="600" y="${560 + i * 40}" height="${6 + i * 4}" fill="#160a33"/>`).join('');
  return svg(w, h, `<defs>${gradient('s', [[0, '#06030f'], [.56, '#2b0f55'], [.57, '#0b0420'], [1, '#12062b']])}${gradient('u', [[0, '#ffd76b'], [.55, '#ff5f8f'], [1, '#b23cff']])}<clipPath id="c"><circle cx="540" cy="560" r="276"/></clipPath></defs>
    <rect width="${w}" height="${h}" fill="url(#s)"/><circle cx="540" cy="560" r="${270 + 5 * Math.sin(t * TAU)}" fill="url(#u)"/><g clip-path="url(#c)">${bars}</g>
    <rect y="${horizon}" width="${w}" height="${h}" fill="#0b0420"/><g stroke="#c65bff" stroke-width="3">${lines}</g>`);
}

function ribbons(t) {
  const [w, h] = [1080, 1350];
  const colors = ['#2b1a6b', '#4a2aa0', '#7a3fd0', '#c14fc4', '#ff6f91', '#ffb27a'];
  return svg(w, h, `<rect width="${w}" height="${h}" fill="#0c0824"/>` + colors.map((c, i) =>
    `<path d="${wave(w, h, 330 + i * 175, [[1, 95, i * .9, 1], [2, 38, i * 1.8, -1]], t)}" fill="${c}"/>`).join(''));
}

function orbits(t) {
  const s = 600;
  const rings = [[70, 3, '#ff8a93', 13], [130, 2, '#bba0ff', 17], [190, -1, '#7fd6ff', 12], [250, 1, '#ffd68a', 15]];
  return svg(s, s, `<rect width="${s}" height="${s}" fill="#0b0912"/><circle cx="300" cy="300" r="30" fill="#ece8f3"/>` + rings.map(([r, k, c, d], i) => {
    const a = k * t * TAU + i * 1.4;
    return `<circle cx="300" cy="300" r="${r}" fill="none" stroke="#38334a" stroke-width="2"/><circle cx="${300 + Math.cos(a) * r}" cy="${300 + Math.sin(a) * r}" r="${d}" fill="${c}"/>`;
  }).join(''));
}

async function animate(name, draw, frames, fps, args) {
  const dir = await mkdtemp(path.join(tmpdir(), 'flexwall-'));
  try {
    for (let i = 0; i < frames; i++) await sharp(draw(i / frames)).png({ compressionLevel: 1 }).toFile(path.join(dir, `${String(i).padStart(4, '0')}.png`));
    execFileSync('ffmpeg', ['-v', 'error', '-y', '-framerate', String(fps), '-i', path.join(dir, '%04d.png'), ...args, path.join(out, name)], { stdio: 'inherit' });
  } finally { await rm(dir, { recursive: true, force: true }); }
}

await mkdir(out, { recursive: true });
await sharp(moon()).webp({ quality: 88 }).toFile(path.join(out, 'luna-violeta.webp'));
await sharp(dunes()).webp({ quality: 88 }).toFile(path.join(out, 'dunas.webp'));
const h264 = ['-c:v', 'libx264', '-crf', '20', '-preset', 'slow', '-pix_fmt', 'yuv420p', '-movflags', '+faststart'];
await animate('reticula-neon.mp4', grid, 60, 30, h264.toSpliced(0, 0, '-vf', 'loop=2:60:0'));
await animate('ondas.mp4', ribbons, 180, 30, h264);
await animate('orbitas.gif', orbits, 80, 20, ['-vf', 'split[a][b];[a]palettegen=max_colors=64[p];[b][p]paletteuse=dither=none', '-loop', '0']);

const common = { author: 'Proyecto FLEXWALL', license: 'CC0 1.0' };
const items = [
  ['luna-violeta', 'webp', 'Luna violeta', 'Luna sobre colinas en penumbra.', 'Espacio', 'IMAGE', 'image/webp', 1440, 1800, null, moon()],
  ['reticula-neon', 'mp4', 'Retícula neón', 'Horizonte retro en movimiento continuo.', 'Cyberpunk', 'VIDEO', 'video/mp4', 1080, 1350, 6000, grid(.3)],
  ['ondas', 'mp4', 'Ondas', 'Capas de color que se deslizan sin fin.', 'Abstractos', 'VIDEO', 'video/mp4', 1080, 1350, 6000, ribbons(0)],
  ['orbitas', 'gif', 'Órbitas', 'Cuatro cuerpos girando a su ritmo.', 'Minimalistas', 'GIF', 'image/gif', 600, 600, 4000, orbits(.1)],
  ['dunas', 'webp', 'Dunas', 'Atardecer cálido en el desierto.', 'Naturaleza', 'IMAGE', 'image/webp', 1440, 1800, null, dunes()],
];
const index = [];
for (const [id, ext, title, description, category, mediaType, mimeType, width, height, durationMs, cover] of items) {
  const thumbnail = `${id}.thumb.jpg`;
  await sharp(cover).resize({ width: 540 }).jpeg({ quality: 84 }).toFile(path.join(out, thumbnail));
  index.push({ file: `${id}.${ext}`, thumbnail, title, description, category, mediaType, mimeType, width, height, durationMs, ...common });
}
await writeFile(path.join(out, 'index.json'), JSON.stringify(index, null, 2) + '\n');
console.log(`Generados ${index.length} fondos en ${out}`);
