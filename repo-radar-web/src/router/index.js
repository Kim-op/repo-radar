import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/', name: 'feed', component: () => import('../views/FeedView.vue') },
  { path: '/score', name: 'score', component: () => import('../views/ScoreView.vue') },
  { path: '/repo/:id', name: 'repo-detail', component: () => import('../views/RepoDetailView.vue') },
  { path: '/admin', name: 'admin', component: () => import('../views/AdminView.vue') },
  { path: '/shelf', name: 'shelf', component: () => import('../views/ShelfView.vue') }
]

export default createRouter({
  history: createWebHistory(),
  routes
})
