// Node 18+. Default: validate the bundled catalog offline. --live also probes
// public manifest text, never video segments or key files.
import assert from 'node:assert/strict';
import { readFile, writeFile } from 'node:fs/promises';

const file = new URL('../app/src/main/assets/channels.json', import.meta.url);
const channels = JSON.parse(await readFile(file, 'utf8'));
assert(Array.isArray(channels) && channels.length && channels.length <= 99, 'Invalid channel count');
const ids = new Set();
const numbers = new Set();
const checks = [];

const legacyHosts = new Set(['23.237.104.106:8080', '23.237.104.27:8080',
  'edge02.cdn.omxx.net', '122.55.252.134:8443']);

function allowed(url) {
  if (/(^|\.)(youtube\.com|youtube-nocookie\.com|youtu\.be|googlevideo\.com)\.?$/i.test(url.hostname)) return false;
  return url.protocol === 'https:' || (url.protocol === 'http:' && legacyHosts.has(url.host) && !url.search);
}

function manifestUrl(value, base) {
  const url = new URL(value, base);
  const path = url.pathname.toLowerCase();
  const dash = path.endsWith('.mpd') && url.protocol === 'https:';
  assert(allowed(url) && !url.username && !url.password && !url.hash &&
    (path.endsWith('.m3u8') || dash), 'Expected an HLS or HTTPS DASH manifest');
  // Bundled links must be reusable without an account. A server-generated
  // child rendition is not copied into the catalog.
  if (!base) {
    const session = /(?:^|[&;])(?:authinfo|userid|usersessionid|sessionid|stbid|deviceid|access_token|authorization|password|token|signature|policy|key-pair-id)=/i;
    assert(!session.test(decodeURIComponent(url.search.slice(1))), 'No session credentials in the catalog');
  }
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
  assert.equal(Object.keys(c).length, 6, c.id + ': unexpected non-TV fields');
  assert(Array.isArray(c.streams) && c.streams.length <= 5 && c.streams.length > 0 &&
    new Set(c.streams).size === c.streams.length,
    c.id + ': invalid source count');
  for (const [index, source] of c.streams.entries()) {
    assert(source.length <= 2048, c.id + ': URL too long');
    const url = manifestUrl(source);
    checks.push([c.id + ' [' + (index + 1) + ']', () => manifest(url)]);
  }
}

const dashCount = channels.flatMap(c => c.streams).filter(s => /\.mpd$/i.test(new URL(s).pathname)).length;
console.log(channels.length + ' direct TV stations, ' + (checks.length - dashCount) +
  ' HLS and ' + dashCount + ' DASH feeds.');
console.log(channels.filter(c => c.streams.length > 1).length + ' stations with mirrors.');

async function download(url, mime) {
  const headers = {'User-Agent': 'FaderTV/1.4 (Android TV)'};
  const response = await fetch(url, { headers, signal: AbortSignal.timeout(12000) });
  if (!response.ok || !allowed(new URL(response.url)) ||
      !mime.test(response.headers.get('content-type') ?? '')) {
    await response.body?.cancel();
    throw Error('Unexpected response: ' + response.status + ' ' + response.headers.get('content-type'));
  }
  return { text: await response.text(), location: response.url };
}

async function manifest(url, master = true) {
  if (/\.mpd$/i.test(url.pathname)) {
    const { text } = await download(url, /dash\+xml|application\/xml|text\/(?:xml|plain)|octet-stream/i);
    assert(!/<!DOCTYPE|<!ENTITY|<(?:\w+:)?ContentProtection\b/i.test(text), 'Not a clear DASH feed');
    assert(/<(?:\w+:)?MPD\b[^>]*\btype\s*=\s*["']dynamic["']/i.test(text) &&
      /<(?:\w+:)?Period\b/i.test(text) && /<(?:\w+:)?Representation\b/i.test(text) &&
      /(?:mimeType|contentType)\s*=\s*["']video(?:\/|["'])/i.test(text), 'Not a live DASH video manifest');
    return 'DASH live manifest';
  }
  const { text, location } = await download(url, /mpegurl|text\/plain|application\/octet-stream/i);
  assert(text.trimStart().startsWith('#EXTM3U'), 'Not an HLS manifest');
  const variant = text.match(/^#EXT-X-STREAM-INF:[^\r\n]+\r?\n([^\r\n]+)/m);
  if (variant && master) return manifest(manifestUrl(variant[1].trim(), location), false);
  assert(!text.includes('#EXT-X-ENDLIST') && text.includes('#EXTINF:'), 'Not an active media playlist');
  assert(!/^#EXT-X-KEY:.*METHOD=(?!NONE)/m.test(text), 'Unexpected key requirement');
  return 'HLS sequence ' + (text.match(/^#EXT-X-MEDIA-SEQUENCE:(\d+)/m)?.[1] ?? 'unknown');
}

if (process.argv.includes('--guide')) {
  const lines = [
    '# Fader TV channel numbers', '',
    '**OK** opens the guide. Use left/right to change groups, up/down to browse, and **OK** to watch.',
    'All stations play directly in Fader TV. Press **Back** to dismiss the guide. Hold **OK** for favorites.',
    '', 'Broadcast schedules and regional availability vary. **41** is NBA TV, not a subscription to every game.'
  ];
  for (const group of new Set(channels.map(c => c.group))) {
    lines.push('', '## ' + group, '', '| # | Station | Programming |', '|---:|---|---|');
    for (const c of channels.filter(c => c.group === group)) {
      lines.push('| ' + String(c.number).padStart(2, '0') + ' | ' + c.name.replaceAll('|', '\\|')
        + ' | ' + c.description.replaceAll('|', '\\|') + ' |');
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
