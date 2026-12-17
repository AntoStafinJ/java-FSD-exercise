const TARGET = process.env.API_TARGET || 'https://zero5-spring-boot-approval-workflow-jwt.onrender.com';

export const config = {
  api: {
    bodyParser: false,
  },
};

export default async function handler(req, res) {
  const incoming = new URL(req.url, 'http://localhost');
  const subPath = incoming.searchParams.get('path') || '';
  incoming.searchParams.delete('path');
  const qs = incoming.searchParams.toString();
  const targetUrl = `${TARGET}/api/${subPath}${qs ? `?${qs}` : ''}`;

  const headers = new Headers();
  for (const [key, value] of Object.entries(req.headers)) {
    const lower = key.toLowerCase();
    if (['host', 'origin', 'connection', 'content-length'].includes(lower)) continue;
    if (Array.isArray(value)) {
      value.forEach((v) => headers.append(key, v));
    } else if (value !== undefined) {
      headers.set(key, value);
    }
  }

  let body;
  if (!['GET', 'HEAD'].includes(req.method)) {
    if (req.body !== undefined) {
      body = typeof req.body === 'string' ? req.body : JSON.stringify(req.body);
    } else {
      const chunks = [];
      for await (const chunk of req) chunks.push(chunk);
      if (chunks.length) body = Buffer.concat(chunks);
    }
  }

  const upstream = await fetch(targetUrl, {
    method: req.method,
    headers,
    body,
    redirect: 'manual',
  });

  upstream.headers.forEach((value, key) => {
    const lower = key.toLowerCase();
    if (['content-encoding', 'transfer-encoding', 'connection'].includes(lower)) return;
    if (lower !== 'set-cookie') {
      res.setHeader(key, value);
    }
  });

  const setCookies = upstream.headers.getSetCookie?.() || [];
  if (setCookies.length > 0) {
    res.setHeader('set-cookie', setCookies);
  }

  const buf = Buffer.from(await upstream.arrayBuffer());
  res.status(upstream.status).send(buf);
}
