<template>
  <el-config-provider>
    <!-- 移动端导航条：侧边栏在小屏被隐藏，这里补上主入口，
         否则家人进到内页后没有"回首页/看剧集"的路。 -->
    <nav v-if="isMobile" class="mobile-nav">
      <button
        v-for="item in NAV_ITEMS"
        :key="item.path"
        class="mobile-nav-link"
        :class="{ active: isActive(item.path) }"
        @click="router.push(item.path)"
      >
        {{ item.title }}
      </button>
      <button class="mobile-nav-link" @click="router.push('/user/favorites')">
        收藏
      </button>
    </nav>

    <router-view/>
  </el-config-provider>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'

const router = useRouter()
const route = useRoute()

const NAV_ITEMS = [
  { title: '首页', path: '/channel/choice', match: '/channel' },
  { title: '剧集', path: '/serial', match: '/serial' },
  { title: '人物库', path: '/actors', match: '/actor' }
]

function isActive(path: string) {
  const item = NAV_ITEMS.find(n => n.path === path)
  if (!item) return false
  return route.path === path || route.path.startsWith(item.match)
}

const MOBILE_BREAKPOINT = 768
const windowWidth = ref(typeof window !== 'undefined' ? window.innerWidth : 1280)
const isMobile = computed(() => windowWidth.value < MOBILE_BREAKPOINT)
function syncWidth() {
  windowWidth.value = window.innerWidth
}
onMounted(() => {
  syncWidth()
  window.addEventListener('resize', syncWidth)
})
onUnmounted(() => {
  window.removeEventListener('resize', syncWidth)
})
</script>

<style lang="scss" scoped>
.mobile-nav {
  display: flex;
  gap: 18px;
  padding: 10px 14px;
  overflow-x: auto;
  /* 隐藏滚动条但保留滚动能力，避免小屏出现难看的横向条 */
  scrollbar-width: none;
  &::-webkit-scrollbar {
    display: none;
  }
}
.mobile-nav-link {
  flex: 0 0 auto;
  padding: 4px 0;
  border: none;
  background: transparent;
  color: rgba(255, 255, 255, 0.65);
  font-size: 14px;
  cursor: pointer;
  position: relative;
  transition: color 0.2s;
  white-space: nowrap;
  &.active {
    color: #fff;
    font-weight: 600;
    &::after {
      content: '';
      position: absolute;
      left: 0;
      right: 0;
      bottom: -2px;
      height: 2px;
      border-radius: 2px;
      background: var(--wz-brand);
    }
  }
}
</style>