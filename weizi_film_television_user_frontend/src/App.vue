<script setup lang="ts">
import { onMounted } from 'vue'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()

/**
 * 应用启动时恢复登录态。
 * pinia 持久化只能恢复 token，userInfo 需向后端换取，
 * 否则刷新页面后头像/昵称/VIP 状态会丢失。
 */
onMounted(() => {
  userStore.restore().catch(() => undefined)
})
</script>

<template>
  <RouterView />
</template>

<style scoped></style>
