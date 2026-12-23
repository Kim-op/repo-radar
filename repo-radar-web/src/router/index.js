import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/', name: 'feed', component: () => import('../views/FeedView.vue') },
  { path: '/repo/:id', name: 'repo-detail', component: () => import('../views/RepoDetailView.vue') },
  { path: '/admin', name: 'admin', component: () => import('../views/AdminView.vue') }
]

export default createRouter({
  history: createWebHistory(),
  routes
})
