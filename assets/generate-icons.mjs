// Regenerates every app icon from bookkeeper-icon.svg: the PNGs in this folder
// and the copies Android and iOS build from. Run: node assets/generate-icons.mjs
// Needs Chrome (or CHROME=<path to a Chromium browser>) to draw the SVG.
import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { crc32, deflateSync } from 'node:zlib';

const assets = dirname(fileURLToPath(import.meta.url));
const mobile = join(assets, '..', 'mobile');
const res = join(mobile, 'android/app/src/main/res');
const appIconSet = join(mobile, 'ios/Runner/Assets.xcassets/AppIcon.appiconset');

const svg = readFileSync(join(assets, 'bookkeeper-icon.svg'), 'utf8');
const background = svg.match(/<rect[^>]*fill="(#\w+)"/)[1];
const square = svg.replace(/ rx="\d+"/, ''); // full bleed: the platform cuts the corners

// --- PNGs -------------------------------------------------------------------
const jobs = [];
const png = (file, size, { opaque = false } = {}) =>
  jobs.push({ file, size, opaque, svg: opaque ? square : svg });

for (const size of [16, 20, 24, 29, 32, 40, 48, 50, 57, 58, 60, 64, 72, 76, 80, 87, 96, 100, 114, 120, 128, 144,
  152, 167, 180, 192, 256, 512, 1024]) {
  png(join(assets, `bookkeeper-${size}.png`), size);
}
png(join(assets, 'apple-touch-icon.png'), 180, { opaque: true });
png(join(assets, 'bookkeeper-maskable-512.png'), 512, { opaque: true });

for (const [density, size] of Object.entries({ mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 })) {
  png(join(res, `mipmap-${density}/ic_launcher.png`), size);
}
for (const file of readdirSync(appIconSet).filter((name) => name.endsWith('.png'))) {
  const [, points, scale] = file.match(/Icon-App-([\d.]+)x[\d.]+@(\d)x/);
  png(join(appIconSet, file), Math.round(points * scale), { opaque: true }); // iOS rejects an alpha channel
}

/** Chrome always writes an alpha channel, so opaque PNGs are encoded here from its pixels. */
function opaquePng(rgba, size) {
  const rows = Buffer.alloc(size * (size * 3 + 1)); // each row starts with filter type 0
  for (let y = 0, out = 0; y < size; y++) {
    out++;
    for (let x = 0; x < size; x++, out += 3) rgba.copy(rows, out, (y * size + x) * 4, (y * size + x) * 4 + 3);
  }
  const header = Buffer.alloc(13);
  header.writeUInt32BE(size, 0);
  header.writeUInt32BE(size, 4);
  header.set([8, 2], 8); // 8 bits per channel, RGB
  const chunk = (type, data) => {
    const body = Buffer.concat([Buffer.from(type), data]);
    const length = Buffer.alloc(4);
    const crc = Buffer.alloc(4);
    length.writeUInt32BE(data.length);
    crc.writeUInt32BE(crc32(body));
    return Buffer.concat([length, body, crc]);
  };
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk('IHDR', header), chunk('IDAT', deflateSync(rows, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

const browser = [
  process.env.CHROME,
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
  '/usr/bin/google-chrome',
].find((path) => path && existsSync(path));
if (!browser) throw new Error('Chrome not found; set CHROME to its path');

const work = mkdtempSync(join(tmpdir(), 'bookkeeper-icons-'));
try {
  const page = join(work, 'page.html');
  writeFileSync(page, `<pre></pre><script type="module">
    const out = [];
    for (const { svg, size, opaque } of ${JSON.stringify(jobs)}) {
      const image = new Image();
      image.src = 'data:image/svg+xml,' + encodeURIComponent(svg);
      await image.decode();
      const canvas = Object.assign(document.createElement('canvas'), { width: size, height: size });
      const context = canvas.getContext('2d');
      context.drawImage(image, 0, 0, size, size);
      out.push(opaque
        ? new Uint8Array(context.getImageData(0, 0, size, size).data.buffer).toBase64()
        : canvas.toDataURL('image/png').split(',')[1]);
    }
    document.querySelector('pre').textContent = 'PNGS:' + out.join(' ') + ':END';
  </script>`);
  const dom = execFileSync(browser, ['--headless', '--disable-gpu', `--user-data-dir=${join(work, 'profile')}`,
    '--virtual-time-budget=20000', '--dump-dom', pathToFileURL(page).href],
  { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024, stdio: ['ignore', 'pipe', 'ignore'], timeout: 60000 });
  const images = dom.match(/PNGS:([A-Za-z0-9+/= ]+):END/)?.[1].split(' ');
  if (images?.length !== jobs.length) throw new Error('Chrome did not draw every icon');
  jobs.forEach(({ file, size, opaque }, i) => {
    const data = Buffer.from(images[i], 'base64');
    writeFileSync(file, opaque ? opaquePng(data, size) : data);
  });
} finally {
  rmSync(work, { recursive: true, force: true, maxRetries: 10, retryDelay: 200 });
}

// --- Android adaptive icon --------------------------------------------------
// 108dp canvas; launchers may crop anything outside the middle 66dp circle.
// The SVG group transform is ignored on purpose: this scale replaces it.
const scale = 0.084;
const paths = [...svg.matchAll(/<path ([^>]*)\/>/g)].map(([, attributes]) =>
  Object.fromEntries([...attributes.matchAll(/([\w-]+)="([^"]*)"/g)].map(([, key, value]) => [key, value])));

const vector = (pathOf) => `<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by assets/generate-icons.mjs; do not edit. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group
        android:scaleX="${scale}"
        android:scaleY="${scale}"
        android:translateX="${+(54 - 512 * scale).toFixed(3)}"
        android:translateY="${+(54 - 514 * scale).toFixed(3)}">
${paths.map((path) => `        <path
${Object.entries(pathOf(path)).filter(([, value]) => value && value !== 'none')
    .map(([key, value]) => `            android:${key}="${value}"`).join('\n')} />`).join('\n')}
    </group>
</vector>
`;
const shape = (path) => ({
  pathData: path.d,
  fillColor: path.fill,
  strokeColor: path.stroke,
  strokeWidth: path['stroke-width'],
  strokeLineCap: path['stroke-linecap'],
  strokeLineJoin: path['stroke-linejoin'],
});
const write = (file, text) => {
  mkdirSync(dirname(join(res, file)), { recursive: true });
  writeFileSync(join(res, file), text);
};
write('drawable/ic_launcher_foreground.xml', vector(shape));
// Themed icons (Android 13+) tint a silhouette, so the pages become outlines.
write('drawable/ic_launcher_monochrome.xml',
  vector((path) => ({ ...shape(path), fillColor: 'none', strokeColor: '#000000' })));
write('values/colors.xml', `<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">${background}</color>
</resources>
`);
write('mipmap-anydpi-v26/ic_launcher.xml', `<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
`);
console.log(`${jobs.length} PNGs and the Android adaptive icon generated.`);
