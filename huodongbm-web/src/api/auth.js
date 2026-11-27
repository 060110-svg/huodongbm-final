import request from '../utils/request'

export function login(username, password) {
  return request.post('/login', { username, password })
}

export function register(payload) {
  return request.post('/register', payload)
}

export function checkUsername(username) {
  return request.get('/register/check', { params: { username } })
}

export function getUserInfo() {
  return request.get('/user/info')
}

export function updateProfile(payload) {
  return request.put('/user/profile', payload)
}

export function updatePassword(payload) {
  return request.put('/user/password', payload)
}

export function getHome() {
  return request.get('/home')
}

export function getDashboard() {
  return request.get('/dashboard')
}