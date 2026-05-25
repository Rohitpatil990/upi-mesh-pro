import axios from 'axios'

const api = axios.create({
  baseURL: '/api/v1',
  timeout: 15000
})

api.interceptors.request.use(cfg => {
  const t = localStorage.getItem('jwt')
  if (t) cfg.headers.Authorization = `Bearer ${t}`
  return cfg
})

export const Api = {
  // Auth
  login: (u, p) => api.post('/auth/login', { username: u, password: p }),
  // Demo
  serverKey: () => api.get('/demo/server-key'),
  sendPayment: payload => api.post('/demo/send', payload),
  // Mesh
  meshState: () => api.get('/mesh/state'),
  gossip: () => api.post('/mesh/gossip'),
  flush:  () => api.post('/mesh/flush'),
  reset:  () => api.post('/mesh/reset'),
  routeTo: src => api.get(`/mesh/route/${src}`),
  // Dashboard
  accounts:     () => api.get('/dashboard/accounts'),
  transactions: () => api.get('/dashboard/transactions'),
  devices:      () => api.get('/dashboard/devices'),
  fraud:        () => api.get('/dashboard/fraud'),
  retryQueue:   () => api.get('/dashboard/retry'),
  retryStats:   () => api.get('/dashboard/retry/stats'),
  analytics:    () => api.get('/dashboard/analytics')
}

export default Api
