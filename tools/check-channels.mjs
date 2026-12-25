// Node 18+. Default: validate the bundled catalog offline. --live also probes
// public manifest text and YouTube pages, never video segments or key files.
import assert from 'node:assert/strict';
import { readFile, writeFile } from 'node:fs/promises';

const file = new URL('../app/src/main/assets/channels.json', import.meta.url);
const channels = JSON.parse(await readFile(file, 'utf8'));
assert(Array.isArray(channels) && channels.length && channels.length <= 99, 'Invalid channel count');
const ids = new Set();
const numbers = new Set();
const checks = [];

function hlsUrl(value, base) {
  const url = new URL(value, base);
  assert(url.protocol === 'https:' && !url.username && !url.password && !url.hash &&
    url.pathname.endsWith('.m3u8'), 'Expected an HTTPS HLS playlist');
  return url;
}

for (const c of channels) {
  assert(typeof c.id === 'string' && /^[a-z0-9-]{1,40}$/.test(c.id) && !ids.has(c.id),
    'Invalid or duplicate ID: ' + c.id);
  assert(Number.isInteger(c.number) && c.number >= 1 && c.number <= 99 &&
    !numbers.has(c.number), 'Invalid or duplicate channel: ' + c.number);
  ids.add(c.id);
  numbers.add(c.number);
  assert(['Philippines', 'News', 'Movies', 'Sports', 'Entertainment', 'Cartoons',
    'Documentaries'].includes(c.group), c.id + ': invalid group');
  for (const text of [c.name, c.description]) {
    assert(typeof text === 'string' && text.trim() && !text.includes('\n'), c.id + ': missing label');
  }
  assert(c.name.length <= 45 && c.description.length <= 120, c.id + ': label too long');
  assert(Array.isArray(c.streams) && c.streams.length <= 5 && (c.streams.length || c.youtube),
    c.id + ': invalid source count');
  for (const [index, source] of c.streams.entries()) {
    assert(source.length <= 2048, c.id + ': URL too long');
    const url = hlsUrl(source);
    checks.push([c.id + ' [' + (index + 1) + ']', () => manifest(url)]);
  }
  if (c.youtube) {
    assert(/^https:\/\/www\.youtube\.com\/(?:@[\w.-]+\/(?:live|streams|videos)|watch\?v=[\w-]{11})$/.test(c.youtube),
      c.id + ': invalid YouTube link');
    checks.push([c.id, () => youtube(c.youtube)]);
  }
}

const native = channels.filter(c => c.streams.length).length;
console.log(channels.length + ' channels: ' + native + ' HLS, ' + (channels.length - native) + ' YouTube only.');
console.log(channels.filter(c => c.streams.length > 1).length + ' with HLS mirrors, ' +
  channels.filter(c => c.streams.length && c.youtube).length + ' with YouTube fallback.');

async function download(url, mime) {
  const headers = String(url).includes('www.youtube.com/') ? {} : {'User-Agent': 'FaderTV/1.1 (Android TV)'};
  const response = await fetch(url, { headers, signal: AbortSignal.timeout(12000) });
  if (!response.ok || !response.url.startsWith('https://') ||
      !mime.test(response.headers.get('content-type') ?? '')) {
    await response.body?.cancel();
    throw Error('Unexpected response: ' + response.status + ' ' + response.headers.get('content-type'));
  }
  return { text: await response.text(), location: response.url };
}

async function manifest(url, master = true) {
  const { text, location } = await download(url, /mpegurl|text\/plain|application\/octet-stream/i);
  assert(text.trimStart().startsWith('#EXTM3U'), 'Not an HLS manifest');
  const variant = text.match(/^#EXT-X-STREAM-INF:[^\r\n]+\r?\n([^\r\n]+)/m);
  if (variant && master) return manifest(hlsUrl(variant[1].trim(), location), false);
  assert(!text.includes('#EXT-X-ENDLIST') && text.includes('#EXTINF:'), 'Not an active media playlist');
  assert(!/^#EXT-X-KEY:.*METHOD=(?!NONE)/m.test(text), 'Unexpected key requirement');
  return 'HLS sequence ' + (text.match(/^#EXT-X-MEDIA-SEQUENCE:(\d+)/m)?.[1] ?? 'unknown');
}

async function youtube(url) {
  const { text } = await download(url, /text\/html/i);
  assert(text.includes('YouTube'), 'Not a YouTube page');
  return text.includes('"isLiveNow":true') ? 'YouTube: live' : 'YouTube: page available, live status unknown';
}

if (process.argv.includes('--guide')) {
  const lines = [
    '# Fader TV channel numbers', '',
    'Use the number keys or move left and right through the guide. Hold **OK** to save a favorite.',
    'YouTube live pages may show a replay when the station is off air. A library is not a live simulcast.'
  ];
  for (const group of new Set(channels.map(c => c.group))) {
    lines.push('', '## ' + group, '', '| # | Station | Opens in | Alternative |', '|---:|---|---|---|');
    for (const c of channels.filter(c => c.group === group)) {
      const yt = c.youtube?.endsWith('/videos') ? 'YouTube library'
        : c.youtube?.endsWith('/streams') ? 'YouTube live & replays' : 'YouTube live';
      const direct = c.streams.length > 0;
      const backup = [];
      if (c.streams.length > 1) backup.push('Automatic mirror');
      if (direct && c.youtube) backup.push(yt);
      lines.push('| ' + String(c.number).padStart(2, '0') + ' | ' + c.name.replaceAll('|', '\\|')
        + ' | ' + (direct ? 'Fader TV' : yt) + ' | ' + (backup.join(', ') || '—') + ' |');
    }
  }
  await writeFile(new URL('../docs/channels.md', import.meta.url), lines.join('\n') + '\n');
}

if (process.argv.includes('--live')) {
  // Limit traffic on home Wi-Fi. A reachable manifest is not proof of playback.
  async function worker() {
    while (checks.length) {
      const [name, check] = checks.shift();
      try {
        console.log(name + ': ' + await check());
      } catch (error) {
        console.error(name + ': ' + error.message);
        process.exitCode = 1;
      }
    }
  }
  await Promise.all(Array.from({ length: 4 }, worker));
}
