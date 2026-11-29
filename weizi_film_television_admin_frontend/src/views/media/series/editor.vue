<template>
  <ContentEditorBase
    page-title="电视剧编辑"
    content-type="SERIES"
    back-path="/media/series/manage"
  >
    <template #upload-panel="{ contentId, beforeUpload, onUploaded }">
      <SeriesUploadPanel
        :content-id="contentId"
        :before-upload="beforeUpload"
        @uploaded="onUploaded"
      />
    </template>
  </ContentEditorBase>
</template>

<script setup lang="ts">
import ContentEditorBase from "@/views/media/components/ContentEditorBase.vue";
import SeriesUploadPanel from "@/views/media/components/SeriesUploadPanel.vue";
</script>
