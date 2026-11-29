<template>
  <div
    class="media-track-player"
    :style="{ '--subtitle-offset-px': `${subtitleOffset}px` }"
  >
    <el-alert
      v-if="errorText"
      :title="errorText"
      type="error"
      :closable="false"
      style="margin-bottom: 10px"
    />

    <el-alert
      v-else-if="!playable"
      :title="reasonText"
      type="warning"
      :closable="false"
      style="margin-bottom: 10px"
    />

    <div style="display: flex; gap: 8px; margin-bottom: 10px; flex-wrap: wrap">
      <el-select
        v-model="selectedQuality"
        placeholder="清晰度"
        style="width: 170px"
      >
        <el-option label="自动" :value="-1" />
        <el-option
          v-for="item in qualityList"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>

      <el-select
        v-model="selectedSubtitle"
        placeholder="字幕"
        style="width: 260px"
      >
        <el-option label="关闭字幕" value="off" />
        <el-option
          v-for="item in subtitleList"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>

      <el-select
        v-if="audioList.length > 1"
        v-model="selectedAudio"
        placeholder="音轨"
        style="width: 170px"
      >
        <el-option
          v-for="item in audioList"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>

      <el-button @click="reload">重载</el-button>

      <div
        style="
          display: inline-flex;
          align-items: center;
          gap: 8px;
          min-width: 260px;
        "
      >
        <span style="font-size: 12px; color: #909399; white-space: nowrap"
          >字幕位置</span
        >
        <el-slider
          v-model="subtitleOffset"
          :min="0"
          :max="180"
          :step="2"
          style="width: 180px"
        />
      </div>
    </div>

    <video
      ref="videoRef"
      controls
      playsinline
      crossorigin="anonymous"
      style="width: 100%; max-height: 540px; background: #000"
    />
  </div>
</template>

<script setup lang="ts">
import Hls from "hls.js";
import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  watch
} from "vue";
import { ElMessage } from "element-plus";
import { getToken } from "@/utils/auth";
import {
  getPlaybackOptions,
  type ContentMediaTrack,
  type ContentPlaybackOption
} from "@/api/mediaMeta";

const props = defineProps<{
  contentId?: number;
  episodeId?: number;
}>();

const videoRef = ref<HTMLVideoElement>();
const hlsRef = ref<Hls>();
const playback = ref<ContentPlaybackOption>();
const playable = ref(false);
const errorText = ref("");
const selectedMovieMd5 = ref("");

const selectedQuality = ref<number>(-1);
const selectedSubtitle = ref<string>("off");
const SUBTITLE_OFFSET_STORAGE_KEY = "re-media-track-player-subtitle-offset";
const subtitleOffset = ref<number>(48);

const qualityList = ref<{ label: string; value: number }[]>([]);
const subtitleList = ref<{ label: string; value: string }[]>([]);
const audioList = ref<{ label: string; value: number }[]>([]);
const selectedAudio = ref<number>(-1);
const externalSubtitleTrackMap = new Map<string, HTMLTrackElement>();
const runtimeSubtitleTracksRef = ref<any[]>([]);
const initSessionIdRef = ref(0);
let reloadFallbackUsed = false;

const reasonText = computed(
  () => playback.value?.reason || "暂未可播放（未绑定视频或转码未完成）"
);

function buildPlayUrl(movieMd5: string) {
  if (!movieMd5) {
    return "";
  }
  return `/api/admin/movie/get/movie/${movieMd5}/m3u8`;
}

function applyHlsAuthHeader(xhr: XMLHttpRequest) {
  const token = getToken()?.token;
  if (!token) return;
  // Some runtimes may invoke xhrSetup more than once on the same xhr instance.
  if ((xhr as any).__weiziAuthSet) return;
  xhr.setRequestHeader("Weizi-Authorization", token);
  (xhr as any).__weiziAuthSet = true;
}

function buildExternalSubtitleUrl(track: ContentMediaTrack) {
  if (track.trackId) {
    return `/api/admin/media-meta/subtitle/vtt/${track.trackId}`;
  }
  return track.fileUrl || "";
}

function clearPlayer() {
  initSessionIdRef.value += 1;
  if (hlsRef.value) {
    try {
      hlsRef.value.stopLoad();
      hlsRef.value.detachMedia();
    } catch {
      // ignore teardown errors
    }
    hlsRef.value.destroy();
    hlsRef.value = undefined;
  }
  const video = videoRef.value;
  if (video) {
    for (let i = 0; i < video.textTracks.length; i++) {
      video.textTracks[i].mode = "disabled";
    }
    video.pause();
    video.removeAttribute("src");
    video.load();
  }
  qualityList.value = [];
  subtitleList.value = [];
  externalSubtitleTrackMap.clear();
  selectedQuality.value = -1;
  selectedSubtitle.value = "off";
  audioList.value = [];
  selectedAudio.value = -1;
  runtimeSubtitleTracksRef.value = [];
}

function getTrackDisplayName(track: ContentMediaTrack, fallback: string) {
  return (
    track.displayName ||
    track.customName ||
    track.originalName ||
    track.trackLabel ||
    fallback
  );
}

function getQualityLabel(height?: number, index?: number) {
  if (!height) return `Level-${index ?? "?"}`;
  if (height >= 2160) return "4K";
  if (height >= 1440) return "2K";
  if (height >= 1080) return "1080P";
  if (height >= 720) return "720P";
  if (height >= 480) return "480P";
  if (height >= 360) return "360P";
  return `${height}P`;
}

function audioLangLabel(lang?: string) {
  if (!lang) return "";
  switch ((lang || "").toLowerCase()) {
    case "chi":
    case "zh":
    case "cmn":
      return "中文";
    case "eng":
    case "en":
      return "英语";
    case "jpn":
    case "ja":
      return "日语";
    case "kor":
    case "ko":
      return "韩语";
    case "fre":
    case "fra":
    case "fr":
      return "法语";
    case "ger":
    case "de":
      return "德语";
    case "spa":
    case "es":
      return "西班牙语";
    case "rus":
    case "ru":
      return "俄语";
    case "ita":
    case "it":
      return "意大利语";
    case "por":
    case "pt":
      return "葡萄牙语";
    case "und":
      return "默认音轨";
    default:
      return lang || "";
  }
}

function externalSubtitleKey(track: ContentMediaTrack, index: number) {
  const idPart = track.trackId ?? track.movieMd5 ?? "x";
  return `external:${idPart}:${index}`;
}

function rebuildSubtitleOptions() {
  const counters = new Map<string, number>();
  subtitleList.value = (playback.value?.subtitleTracks || []).map(
    (item, index) => {
      const language = item.languageName || item.languageCode || "字幕";
      const seq = (counters.get(language) || 0) + 1;
      counters.set(language, seq);
      const original = item.originalName || item.trackLabel || "";
      const label = `${language}${seq}${original ? `（${original}）` : ""}`;
      return {
        value: externalSubtitleKey(item, index),
        label
      };
    }
  );

  if (
    selectedSubtitle.value !== "off" &&
    !subtitleList.value.some(i => i.value === selectedSubtitle.value)
  ) {
    selectedSubtitle.value = "off";
  }
}

function rebuildTrackOptionList() {
  rebuildSubtitleOptions();
}

function findFirstVideoLevelIndex(hls: Hls) {
  const levels = hls.levels || [];
  return levels.findIndex(
    l => Number(l?.height || 0) > 0 || Number(l?.width || 0) > 0
  );
}

function setupHlsEvents(hls: Hls, sessionId: number) {
  hls.on(Hls.Events.MANIFEST_PARSED, () => {
    if (sessionId !== initSessionIdRef.value) return;
    qualityList.value = hls.levels.map((l, index) => ({
      value: index,
      label: getQualityLabel(l.height, index)
    }));
    const firstVideoLevel = findFirstVideoLevelIndex(hls);
    if (firstVideoLevel >= 0) {
      const current = Number(hls.currentLevel);
      if (
        !Number.isFinite(current) ||
        current < 0 ||
        current >= hls.levels.length
      ) {
        hls.currentLevel = firstVideoLevel;
      }
    }
    runtimeSubtitleTracksRef.value = hls.subtitleTracks || [];
    const audioTracks = hls.audioTracks || [];
    audioList.value = audioTracks.map((t, index) => ({
      value: index,
      label: audioLangLabel(t.lang) || t.name || `音轨 ${index + 1}`
    }));
    selectedAudio.value = Number.isFinite(hls.audioTrack) ? hls.audioTrack : 0;
    rebuildTrackOptionList();
    nextTick(() => {
      if (sessionId !== initSessionIdRef.value) return;
      mountExternalSubtitleTracks(playback.value?.subtitleTracks || []);
    });
  });

  hls.on(Hls.Events.SUBTITLE_TRACKS_UPDATED, (_event, data: any) => {
    if (sessionId !== initSessionIdRef.value) return;
    runtimeSubtitleTracksRef.value =
      data?.subtitleTracks || hls.subtitleTracks || [];
    rebuildSubtitleOptions();
  });

  hls.on(Hls.Events.AUDIO_TRACKS_UPDATED, (_event, data: any) => {
    if (sessionId !== initSessionIdRef.value) return;
    const tracks = data?.audioTracks || hls.audioTracks || [];
    audioList.value = tracks.map((t, index) => ({
      value: index,
      label: audioLangLabel(t.lang) || t.name || `音轨 ${index + 1}`
    }));
  });

  hls.on(Hls.Events.ERROR, (_event, data) => {
    if (!data?.fatal || sessionId !== initSessionIdRef.value) return;
    if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
      hls.startLoad();
      return;
    }
    if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
      hls.recoverMediaError();
      return;
    }
    if (!reloadFallbackUsed) {
      reloadFallbackUsed = true;
      initPlayer();
      return;
    }
    ElMessage.error(`播放器异常：${data.type}/${data.details}`);
  });
}

function mountExternalSubtitleTracks(subtitleTracks: ContentMediaTrack[]) {
  const video = videoRef.value;
  if (!video) return;

  const oldTracks = video.querySelectorAll("track[data-external='1']");
  oldTracks.forEach(item => item.remove());
  externalSubtitleTrackMap.clear();

  subtitleTracks.forEach((item, index) => {
    const key = externalSubtitleKey(item, index);
    const src = buildExternalSubtitleUrl(item);
    if (!src) return;
    const track = document.createElement("track");
    track.kind = "subtitles";
    track.label = getTrackDisplayName(
      item,
      item.languageName || item.languageCode || `字幕-${index + 1}`
    );
    track.srclang = item.languageCode || "und";
    track.src = src;
    track.setAttribute("data-external", "1");
    track.setAttribute("data-external-key", key);
    track.addEventListener("load", () => {
      applySubtitle();
    });
    video.appendChild(track);
    externalSubtitleTrackMap.set(key, track);
  });

  // Rebuild once external tracks are mounted to ensure option list matches latest state.
  rebuildSubtitleOptions();
}

function applyQuality() {
  if (!hlsRef.value) return;
  hlsRef.value.currentLevel = Number(selectedQuality.value);
}

function applyAudio() {
  const hls = hlsRef.value;
  if (hls && (hls.audioTracks || []).length > 0) {
    hls.audioTrack = Number(selectedAudio.value);
    return;
  }
  const video = videoRef.value;
  const nativeTracks = (video as any)?.audioTracks;
  if (nativeTracks && nativeTracks.length) {
    for (let i = 0; i < nativeTracks.length; i++) {
      nativeTracks[i].enabled = i === Number(selectedAudio.value);
    }
  }
}

function applySubtitle() {
  const video = videoRef.value;
  if (!video) return;

  const value = selectedSubtitle.value;
  if (hlsRef.value) {
    hlsRef.value.subtitleTrack = -1;
  }

  for (let i = 0; i < video.textTracks.length; i++) {
    video.textTracks[i].mode = "disabled";
  }

  if (!value || value === "off") {
    return;
  }

  const externalIndex = externalSubtitleTrackMap.get(value);
  if (externalIndex?.track) {
    externalIndex.track.mode = "showing";
    return;
  }

  const domTrack = video.querySelector(
    `track[data-external-key=\"${value}\"]`
  ) as HTMLTrackElement | null;
  if (domTrack?.track) {
    domTrack.track.mode = "showing";
  }
}

async function initPlayer() {
  const sessionId = initSessionIdRef.value + 1;
  initSessionIdRef.value = sessionId;
  clearPlayer();
  initSessionIdRef.value = sessionId;
  errorText.value = "";
  playable.value = false;

  if (!props.contentId && !props.episodeId) {
    errorText.value = "contentId/episodeId 至少要传一个";
    return;
  }

  const res = await getPlaybackOptions({
    contentId: props.contentId,
    episodeId: props.episodeId
  });
  if (sessionId !== initSessionIdRef.value) return;
  if (res.code !== 200 || !res.data) {
    errorText.value = res.msg || "获取播放能力失败";
    return;
  }

  playback.value = res.data;
  playable.value = !!res.data.playable;
  rebuildTrackOptionList();
  // Do not hard-block here: backend playable flag may lag behind m3u8 readiness.

  const md5 = (res.data.movieMd5List || []).find((i: string) => !!i);
  if (!md5) {
    errorText.value = playable.value
      ? "未找到可播放视频"
      : "暂不可播放（未绑定视频或转码未完成）";
    return;
  }
  selectedMovieMd5.value = md5;
  rebuildTrackOptionList();

  // 后端状态偶发延迟时，仍尝试按已绑定视频发起播放；失败由HLS错误处理兜底。
  // 不再重复弹warning，避免用户频繁被提示

  const playUrl = buildPlayUrl(md5);
  if (!playUrl) {
    errorText.value = "未登录或token失效";
    return;
  }

  const video = videoRef.value;
  if (!video) {
    errorText.value = "播放器初始化失败";
    return;
  }

  if (Hls.isSupported()) {
    const hls = new Hls({
      lowLatencyMode: false,
      backBufferLength: 90,
      // Keep forward buffer around 5 minutes instead of aggressively buffering too much.
      maxBufferLength: 300,
      maxMaxBufferLength: 300,
      maxBufferSize: 60 * 1000 * 1000,
      xhrSetup: xhr => {
        applyHlsAuthHeader(xhr);
      }
    });
    hlsRef.value = hls;
    setupHlsEvents(hls, sessionId);
    hls.loadSource(playUrl);
    hls.attachMedia(video);
  } else if (video.canPlayType("application/vnd.apple.mpegurl")) {
    video.src = playUrl;
    runtimeSubtitleTracksRef.value = [];
    rebuildTrackOptionList();
    mountExternalSubtitleTracks(playback.value?.subtitleTracks || []);
    video.onloadedmetadata = () => {
      const at = (video as any).audioTracks;
      if (at && at.length) {
        audioList.value = Array.from(at).map((t: any, i: number) => ({
          value: i,
          label: audioLangLabel(t.language) || t.label || `音轨 ${i + 1}`
        }));
        selectedAudio.value = 0;
      }
      applySubtitle();
    };
  } else {
    errorText.value = "浏览器不支持HLS播放";
  }
}

function reload() {
  reloadFallbackUsed = false;
  initPlayer();
}

watch(selectedQuality, applyQuality);
watch(selectedSubtitle, applySubtitle);
watch(selectedAudio, applyAudio);
watch(selectedMovieMd5, () => {
  rebuildSubtitleOptions();
});
watch(
  () => [props.contentId, props.episodeId],
  () => {
    initPlayer();
  }
);
watch(subtitleOffset, value => {
  localStorage.setItem(SUBTITLE_OFFSET_STORAGE_KEY, String(value));
});

onMounted(() => {
  const savedOffset = Number(
    localStorage.getItem(SUBTITLE_OFFSET_STORAGE_KEY) || "48"
  );
  subtitleOffset.value = Number.isFinite(savedOffset)
    ? Math.min(180, Math.max(0, savedOffset))
    : 48;
  initPlayer();
});

onBeforeUnmount(() => {
  clearPlayer();
});
</script>

<style scoped>
.media-track-player :deep(video::cue) {
  color: #fff;
  background: transparent;
  -webkit-text-stroke: 1px #000;
  text-shadow:
    -1px -1px 0 #000,
    1px -1px 0 #000,
    -1px 1px 0 #000,
    1px 1px 0 #000,
    0 0 2px #000;
}
</style>
