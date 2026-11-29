import router from '@/router/index.ts'
import { getMovieChannelList } from '@/api/channel/index.ts'
import { useScrollAndLoadStore } from '@/stores/scrollAndLoadStroe.ts'
import { useUserStore } from '@/stores/user'

const scrollAndLoadStore = useScrollAndLoadStore();
scrollAndLoadStore.setParams({
    pageNum: 1,
    pageSize: 30,
    channelId: null,
})
scrollAndLoadStore.setCustomMethod(getMovieChannelList);

// 登录态守卫：标记 requiresAuth 的路由需要登录
router.beforeEach((to: any, _from: any, next: any) => {
  const userStore = useUserStore()
  if (to.meta?.requiresAuth && !userStore.isLogin) {
    next({ path: '/login', query: { redirect: to.fullPath } })
  } else {
    next()
  }
})
