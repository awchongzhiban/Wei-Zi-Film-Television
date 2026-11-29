import 'vue'

// Element Plus 图标通过 app.config.globalProperties.$icon 注册为全局属性，
// 此处补充类型声明，供模板中的 $icon[xxx] 使用（不影响 vue 其他导出）。
declare module 'vue' {
  interface ComponentCustomProperties {
    $icon: Record<string, any>
  }
}
