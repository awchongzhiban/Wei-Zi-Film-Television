import {createRouter, createWebHistory, RouteRecordRaw} from 'vue-router'
// 引入Layout
import Layout from '@/layout/index.vue'

// 配置路由规则
const routes: RouteRecordRaw[] = [
  // 重定向根路径到/index
  {
    path: '',
    redirect: '/channel/choice'
  },
  // 主路由配置，使用Layout作为布局组件，并包含子路由
  {
    path: '/channel',
    component: Layout,
    children: [ // 将children改为数组形式
      {
        path: 'choice', // 子路由的path留空或使用'/'表示作为父路由的默认子路由
        name: 'Home',
        component: import('@/views/home-page.vue') // 使用动态导入语法
      }
    ]
  },
  // 影片详情
  {
    path: '/detail/:movieMd5',
    component: Layout,
    children: [
      {
        path: '',
        name: 'MovieDetail',
        component: import('@/views/detail/index.vue'),
        meta: { title: '影片详情' }
      }
    ]
  },
  // 播放页（会员影片的登录门控在页面内部处理）
  {
    path: '/play/:movieMd5',
    component: Layout,
    children: [
      {
        path: '',
        name: 'MoviePlay',
        component: import('@/views/play/index.vue'),
        meta: { title: '播放' }
      }
    ]
  },
  // 剧集列表
  {
    path: '/serial',
    component: Layout,
    children: [
      {
        path: '',
        name: 'SerialList',
        component: import('@/views/serial/index.vue'),
        meta: { title: '剧集' }
      }
    ]
  },
  // 剧集详情
  {
    path: '/serial/:contentId',
    component: Layout,
    children: [
      {
        path: '',
        name: 'SerialDetail',
        component: import('@/views/serial/detail.vue'),
        meta: { title: '剧集详情' }
      }
    ]
  },
  // 个人中心（需登录）
  {
    path: '/user',
    component: Layout,
    children: [
      {
        path: '',
        name: 'UserCenter',
        component: import('@/views/user/index.vue'),
        meta: { requiresAuth: true, title: '个人中心' }
      },
      {
        path: 'favorites',
        name: 'UserFavorites',
        component: import('@/views/user/favorites.vue'),
        meta: { requiresAuth: true, title: '我的收藏' }
      },
      {
        path: 'history',
        name: 'UserHistory',
        component: import('@/views/user/history.vue'),
        meta: { requiresAuth: true, title: '观看历史' }
      }
    ]
  },
  // 人物库（演员/导演列表）
  {
    path: '/actors',
    component: Layout,
    children: [
      {
        path: '',
        name: 'ActorList',
        component: import('@/views/actor/list.vue'),
        meta: { title: '人物库' }
      }
    ]
  },
  // 人物详情（演员/导演）
  {
    path: '/actor/:actorId',
    component: Layout,
    children: [
      {
        path: '',
        name: 'ActorDetail',
        component: import('@/views/actor/index.vue'),
        meta: { title: '人物详情' }
      }
    ]
  },
  // 搜索结果页（顶部搜索框回车进入）
  {
    path: '/search',
    component: Layout,
    children: [
      {
        path: '',
        name: 'Search',
        component: import('@/views/search/index.vue'),
        meta: { title: '搜索' }
      }
    ]
  },
  // 登录/注册（独立页）
  {
    path: '/login',
    name: 'Login',
    component: import('@/views/login/index.vue'),
    meta: { title: '登录/注册' }
  },
  // 404 兜底：必须放在最后。
  // 没有它，任何拼错的 URL（或分享出去的失效链接）都会渲染成整页白屏，
  // 家人遇到会以为"网站坏了"。这里给明确的提示和回首页/返回的出口。
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: import('@/views/error/404.vue'),
    meta: { title: '页面不存在' }
  }
];


// 创建路由
const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  // 使用路路由规则常量
  routes
})

// 导出router
export default router
