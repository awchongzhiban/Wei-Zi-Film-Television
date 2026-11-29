import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type WeiZiResult<T = any> = {
  code: number;
  msg?: string;
  data?: T;
};

export type ContentMediaTrack = {
  trackId: number;
  contentId?: number;
  episodeId?: number;
  movieMd5: string;
  trackType: "AUDIO" | "SUBTITLE";
  sourceType: "INTERNAL" | "EXTERNAL";
  trackIndex?: number;
  languageId?: number;
  languageCode?: string;
  languageName?: string;
  trackLabel?: string;
  originalName?: string;
  customName?: string;
  displayName?: string;
  isDefault?: boolean;
  sort?: number;
  fileName?: string;
  fileUrl?: string;
  status?: string;
};

export type ContentPlaybackOption = {
  contentId?: number;
  episodeId?: number;
  playable: boolean;
  reason?: string;
  movieMd5List: string[];
  audioTracks: ContentMediaTrack[];
  subtitleTracks: ContentMediaTrack[];
};

export const getPlaybackOptions = (params: {
  contentId?: number;
  episodeId?: number;
}) => {
  return http.request<WeiZiResult<ContentPlaybackOption>>(
    "get",
    baseAdminUrlApi("media-meta/playback/options"),
    {
      params
    }
  );
};

export type MediaLanguage = {
  languageId: number;
  languageCode: string;
  languageName: string;
  languageNativeName?: string;
  sort?: number;
  enabled?: boolean;
};

export const getLanguageList = (params?: {
  languageCode?: string;
  languageName?: string;
  enabled?: boolean;
}) => {
  return http.request<WeiZiResult<MediaLanguage[]>>(
    "get",
    baseAdminUrlApi("media-meta/language/list"),
    { params }
  );
};

export const saveLanguage = (data: Partial<MediaLanguage>) => {
  return http.request<WeiZiResult<number>>(
    "post",
    baseAdminUrlApi("media-meta/language/save"),
    { data }
  );
};

export const updateLanguage = (data: Partial<MediaLanguage>) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("media-meta/language/update"),
    { data }
  );
};

export const deleteLanguage = (languageId: number) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("media-meta/language/delete"),
    { params: { languageId } }
  );
};

export type ContentMediaTrackPayload = Partial<ContentMediaTrack> & {
  contentId?: number;
  episodeId?: number;
};

export const getTrackList = (params: {
  contentId?: number;
  episodeId?: number;
  trackType?: "AUDIO" | "SUBTITLE";
}) => {
  return http.request<WeiZiResult<ContentMediaTrack[]>>(
    "get",
    baseAdminUrlApi("media-meta/track/list"),
    { params }
  );
};

export const saveTrack = (data: ContentMediaTrackPayload) => {
  return http.request<WeiZiResult<number>>(
    "post",
    baseAdminUrlApi("media-meta/track/save"),
    { data }
  );
};

export const updateTrack = (data: ContentMediaTrackPayload) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("media-meta/track/update"),
    { data }
  );
};

export const deleteTrack = (trackId: number) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("media-meta/track/delete"),
    { params: { trackId } }
  );
};
