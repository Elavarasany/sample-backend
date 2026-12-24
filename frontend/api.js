// Copy to src/api.js in your React (Vite) app. Set VITE_API_URL=https://your-backend.onrender.com
const BASE = import.meta.env.VITE_API_URL || 'http://localhost:8080';
let registering;

async function raw(path, { method = 'GET', body, token } = {}) {
  const res = await fetch(BASE + path, {
    method,
    headers: {
      ...(body && { 'Content-Type': 'application/json' }),
      ...(token && { Authorization: `Bearer ${token}` }),
    },
    body: body && JSON.stringify(body),
  });
  if (!res.ok) {
    const err = await res.json().catch(() => ({}));
    throw Object.assign(new Error(err.error || 'Something went wrong'), { status: res.status });
  }
  return res.status === 204 ? null : res.json();
}

async function getToken() {
  const saved = localStorage.getItem('vs-token');
  if (saved) return saved;
  registering ||= raw('/api/devices', { method: 'POST' })
    .then((d) => {
      localStorage.setItem('vs-token', d.token);
      localStorage.setItem('vs-recovery', d.recoveryCode); // show this in Settings
      return d.token;
    })
    .finally(() => { registering = null; });
  return registering;
}

// A failed token is never replaced silently: that would orphan the user's posts.
const auth = async (path, opts) => raw(path, { ...opts, token: await getToken() });

export const api = {
  search: (params = {}) => raw('/api/services?' + new URLSearchParams(
    Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== ''))),
  myPosts: () => auth('/api/services/mine'),
  createPost: (body) => auth('/api/services', { method: 'POST', body }),
  updatePost: (id, body) => auth(`/api/services/${id}`, { method: 'PUT', body }),
  deletePost: (id) => auth(`/api/services/${id}`, { method: 'DELETE' }),
  reportPost: (id) => auth(`/api/services/${id}/report`, { method: 'POST' }),
  sendRequest: (body) => auth('/api/requests', { method: 'POST', body }),
  sentRequests: () => auth('/api/requests/sent'),
  incomingRequests: () => auth('/api/requests/incoming'),
  setStatus: (id, status) => auth(`/api/requests/${id}`, { method: 'PATCH', body: { status } }),
  refresh: async () => localStorage.setItem('vs-token', (await auth('/api/devices/refresh', { method: 'POST' })).token),
  recover: async (code) => {
    const d = await raw('/api/devices/recover', { method: 'POST', body: { code } });
    localStorage.setItem('vs-token', d.token);
    localStorage.setItem('vs-recovery', code.trim().toUpperCase());
  },
};

export const getPosition = () => new Promise((resolve) => {
  navigator.geolocation.getCurrentPosition(
    (p) => resolve({ lat: p.coords.latitude, lng: p.coords.longitude }),
    () => resolve({}), // permission refused: search without distance
    { timeout: 10000 },
  );
});
// Example: api.search({ ...(await getPosition()), radiusKm: 10, category: 'JCB' })
// Call api.refresh() once on app start when a token already exists.
