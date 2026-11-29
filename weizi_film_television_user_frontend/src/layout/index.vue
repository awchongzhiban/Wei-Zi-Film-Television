<template>
    <div class="common-layout">
    <el-container :style="{ minHeight: minHeight + 'px' }">
      <el-header
          :style="headerStyle">
        <Header/>
      </el-header>
      <!-- 侧边导航：小屏隐藏。主导航在 Header 里已有（首页/剧集/人物库），
           隐藏侧栏不会让家人"找不到路"，反而避免手机上元素挤成一团。 -->
      <el-aside
          v-show="!isMobile"
          :style="asideStyle">
        <el-scrollbar>
          <Aside/>
        </el-scrollbar>
      </el-aside>
      <el-main
               :style="mainStyle">
        <div ref="scrollableContainerRef">
          <Main/>
        </div>
      </el-main>
    </el-container>
  </div>
</template>

<script setup lang="ts">
// 导入左侧导航组件
import Aside from './Aside/index.vue'
import Header from './Header/index.vue'
import Main from './Main/index.vue'
import { ref, onMounted, onUnmounted, computed } from 'vue';
import { storeToRefs } from 'pinia';
import { useScrollAndLoadStore } from "@/stores/scrollAndLoadStroe.ts";
import { WeiZiResult } from "@/utils/result/WeiZiResult.ts";
const scrollAndLoadStore = useScrollAndLoadStore();
const { isHasCustomMethod, isLoading, isFinish, params, customMethod } = storeToRefs(scrollAndLoadStore);
// 使用ref定义响应式数据
const height = ref(0);
// 最小高度用于监听页面缩放事件
const minHeight = ref(0);
// 使用ref定义响应式数据
const isScrolledPastThreshold = ref(false);
const scrollableContainerRef = ref<HTMLElement | null>(null);

/**
 * 移动端断点。
 *
 * 原先整个布局写死 min-width:1024px，手机上会出现横向滚动条、
 * 元素重叠，等于"只能 PC 用"。家庭场景大量使用手机/平板/电视浏览器，
 * 因此这里统一按 768px 断点做响应式（≥768 视为桌面）。
 */
const MOBILE_BREAKPOINT = 768;
const windowWidth = ref(
  typeof window !== 'undefined' ? window.innerWidth : 1280
);
const isMobile = computed(() => windowWidth.value < MOBILE_BREAKPOINT);

function syncWindowWidth() {
  windowWidth.value = window.innerWidth;
}

let scrollHandlerTimeout: ReturnType<typeof setTimeout> | null = null; // 在组件作用域外定义计时器引用

onMounted(() => {
    getHeight();
    // 监听页面缩放事件
    minHeight.value = document.documentElement.clientHeight;
    syncWindowWidth();
    window.addEventListener('resize',getHeight)
    window.addEventListener('resize', syncWindowWidth)
    window.addEventListener('scroll', handleScroll);
})

// 在onUnmounted中移除滚动监听器
onUnmounted(() => {
  window.removeEventListener('resize',getHeight)
  window.removeEventListener('resize', syncWindowWidth)
  window.removeEventListener('scroll', handleScroll);
});

// 桌面端 header 高度（移动端会压缩，给内容让出更多空间）
const HEADER_H_DESKTOP = 84;
const HEADER_H_MOBILE = 60;

// 创建计算属性来返回el-header的样式
const headerStyle = computed(() => {
  const opacityValue = isScrolledPastThreshold.value ? 0.9 : 0;
  const overallOpacity = isScrolledPastThreshold.value ? 0.9 : 0.2;
  return {
    position: 'fixed',
    // 原先写死 1024px 是移动端横向滚动的根源，这里改为按断点取值
    minWidth: isMobile.value ? '0' : '1024px',
    width: '100%',
    top: '0',
    left: '0',
    right: '0',
    height: (isMobile.value ? HEADER_H_MOBILE : HEADER_H_DESKTOP) + 'px',
    padding: isMobile.value ? '0 12px' : undefined,
    backgroundImage: `linear-gradient(0deg, rgba(20,20,20,${opacityValue}) 1%, rgba(20,20,20,${overallOpacity}) 99%)`,
    zIndex: 14,
  };
});

// 创建计算属性来返回el-aside的样式
const asideStyle = computed(() => {
  const opacityValue = isScrolledPastThreshold.value ? 0.9 : 0;
  const overallOpacity = isScrolledPastThreshold.value ? 0.9 : 0.2;
  return {
    position: 'fixed',
    height: height + 'px',
    top: '0',
    bottom: '0',
    left: '0',
    width: '180px',
    backgroundImage: `linear-gradient(-90deg,rgba(20,20,20,${opacityValue}) 1%,rgba(20,20,20,${overallOpacity}) 99%)`,
    zIndex: 13,
    paddingTop: HEADER_H_DESKTOP + 'px',
    paddingBottom: '15px'
  };
});

// 主内容区：桌面端留出侧栏宽度，移动端顶满并让出压缩后的 header 高度
const mainStyle = computed(() => ({
  paddingBottom: '15px',
  paddingLeft: isMobile.value ? '0' : '180px',
  paddingTop: (isMobile.value ? HEADER_H_MOBILE : HEADER_H_DESKTOP) + 'px',
  backgroundColor: 'rgb(16,16,16)'
}));

// 获取当前窗口高度
function getHeight() {
  height.value = document.documentElement.clientHeight;
}

// 直接定义方法
function handleScroll() {
  const scrollTop = document.querySelector('.poster_mask')?.getBoundingClientRect().top;
  // 监听这个高度是否小于100,如果小于100就直接设置为true
  isScrolledPastThreshold.value = scrollTop ? scrollTop < -200 : true;
  if (scrollHandlerTimeout !== null) {
    clearTimeout(scrollHandlerTimeout); // 清除之前的计时器
  }
  // 设置新的计时器，等待一段时间后执行处理逻辑
  scrollHandlerTimeout = setTimeout(() => {
    if (!scrollableContainerRef.value) return;

    const isAtBottom = scrollableContainerRef.value.scrollTop + scrollableContainerRef.value.clientHeight >= scrollableContainerRef.value.scrollHeight;
    if (isAtBottom && !isLoading.value && !isFinish.value && isHasCustomMethod.value) {
      getResultDataForm();
    }
  }, 250); // 防抖等待时间，可根据需要调整
}

function getResultDataForm(){
  scrollAndLoadStore.setIsLoading(true);
  customMethod.value?.(params.value)?.then((res: WeiZiResult) => {
    if (res.data.code === 200 && res.data.data) {
      scrollAndLoadStore.setResultData(res.data.data);
      const nextPageNum = (params.value.pageNum || 0) + 1;
      scrollAndLoadStore.setParams({ ...params.value, pageNum: nextPageNum });

    } else if (!res.data.data || res.data.data.length < 10) {
      // 判断是否已经加载完所有数据
      scrollAndLoadStore.setIsFinish(true);
    }
  }).finally(() => {
    scrollAndLoadStore.setIsLoading(false);
  });
}

</script>

<style lang="scss" scoped>
.el-main {
  padding: 0;
}
</style>