<template>
  <ContentEditorBase
    page-title="电影编辑"
    content-type="MOVIE"
    back-path="/media/movie/manage"
  >
    <template #upload-panel="{ contentId, beforeUpload, onUploaded }">
      <MovieUploadPanel
        :content-id="contentId"
        :before-upload="beforeUpload"
        @uploaded="onUploaded"
      />
    </template>
  </ContentEditorBase>
</template>

<script setup lang="ts">
import ContentEditorBase from "@/views/media/components/ContentEditorBase.vue";
import MovieUploadPanel from "@/views/media/components/MovieUploadPanel.vue";
</script>
