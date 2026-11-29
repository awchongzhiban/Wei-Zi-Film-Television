<template>
  <div class="notfound-page">
    <div class="notfound-code">404</div>
    <h2 class="notfound-title">页面走丢了</h2>
    <p class="notfound-desc">
      这个地址不存在，可能是链接过期或输入有误。
    </p>
    <div class="notfound-actions">
      <el-button type="primary" @click="goHome">回到首页</el-button>
      <el-button @click="goBack">返回上一页</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()

function goHome() {
  router.replace('/channel/choice')
}
function goBack() {
  // 没有历史记录时（例如直接粘贴链接打开）退回首页，避免点"返回"后仍是白屏
  if (window.history.length > 1) {
    router.back()
  } else {
    goHome()
  }
}
</script>

<style lang="scss" scoped>
.notfound-page {
  min-height: 60vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 60px 20px;
}
.notfound-code {
  font-size: 88px;
  font-weight: 800;
  line-height: 1;
  background: linear-gradient(135deg, #0098ff, #43e700);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}
.notfound-title {
  margin: 16px 0 8px;
  font-size: 20px;
  color: var(--wz-text-primary);
}
.notfound-desc {
  margin: 0 0 24px;
  font-size: 14px;
  color: var(--wz-text-placeholder);
}
.notfound-actions {
  display: flex;
  gap: 12px;
}

@media (max-width: 768px) {
  .notfound-code {
    font-size: 64px;
  }
}
</style>
