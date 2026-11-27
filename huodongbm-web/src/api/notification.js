import request from '../utils/request'

export function getNotifications() {
  return request.get('/notifications')
}

export function readAllNotifications() {
  return request.post('/notifications/read-all')
}

export function readNotification(id) {
  return request.post(`/notifications/${id}/read`)
}

export function deleteNotification(id) {
  return request.delete(`/notifications/${id}`)
}