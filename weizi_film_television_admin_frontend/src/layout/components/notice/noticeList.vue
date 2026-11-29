<script setup lang="ts">
import { PropType } from "vue";
import { ListItem } from "./data";
import NoticeItem from "./noticeItem.vue";

const props = defineProps({
  list: {
    type: Array as PropType<Array<ListItem>>,
    default: () => []
  }
});

const emit = defineEmits<{
  (e: "item-click", item: ListItem): void;
}>();
</script>

<template>
  <div v-if="props.list.length">
    <NoticeItem
      v-for="(item, index) in props.list"
      :key="index"
      :noticeItem="item"
      @item-click="emit('item-click', $event)"
    />
  </div>
  <el-empty v-else description="暂无消息" />
</template>
