import axios from 'axios';

export interface ExtractedVideoInfo {
  videoId: string;
  title: string;
  artist: string;
  duration: number;
  thumbnailUrl: string;
}

// Reliable open-source fallback instances for direct client-side stream extraction
const PIPED_INSTANCES = [
  'https://api.piped.private.coffee',
  'https://pipedapi.lunar.icu',
  'https://pipedapi.adminforge.de',
  'https://pipedapi.kavin.rocks',
  'https://piped-api.garudalinux.org',
  'https://pipedapi.drgns.space',
  'https://pipedapi.mha.fi',
];

const INVIDIOUS_INSTANCES = [
  'https://inv.tux.pizza',
  'https://invidious.nerdvpn.de',
  'https://invidious.drgns.space',
  'https://vid.puffyan.us',
  'https://invidious.flokinet.to',
  'https://invidious.projectsegfau.lt',
];

const COBALT_INSTANCES = [
  'https://co.wuk.sh',
  'https://api.cobalt.tools',
  'https://cobalt.stream',
  'https://cobalt-api.kwiatek.xyz',
];

// Extract YouTube video ID from various link formats
export const extractVideoId = (url: string): string | null => {
  if (!url) return null;
  const cleanUrl = url.trim();

  // Standard watch, Shorts, Embed, youtu.be, mobile (m.youtube), YouTube Music (music.youtube)
  const match = cleanUrl.match(
    /(?:https?:\/\/)?(?:www\.|m\.|music\.)?(?:youtube\.com\/(?:watch\?.*v=|embed\/|v\/|shorts\/)|youtu\.be\/)([a-zA-Z0-9_-]{11})/i
  );
  if (match && match[1]) {
    return match[1];
  }

  // Direct 11-char video ID
  if (/^[a-zA-Z0-9_-]{11}$/.test(cleanUrl)) {
    return cleanUrl;
  }

  return null;
};

// Fetch video metadata using official oEmbed + fallback
export const fetchVideoInfo = async (urlOrId: string): Promise<ExtractedVideoInfo> => {
  const videoId = extractVideoId(urlOrId);
  if (!videoId) {
    throw new Error('Invalid YouTube URL or Video ID');
  }

  // Try YouTube oEmbed first (fast & no CORS issues)
  try {
    const oembedUrl = `https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=${videoId}&format=json`;
    const res = await axios.get(oembedUrl, { timeout: 5000 });

    let title = res.data.title || 'Unknown Track';
    let artist = res.data.author_name || 'YouTube Audio';

    // Clean up common "Artist - Title" format in video titles
    if (title.includes(' - ')) {
      const parts = title.split(' - ');
      artist = parts[0].trim();
      title = parts.slice(1).join(' - ').trim();
    }

    return {
      videoId,
      title,
      artist,
      duration: 210, // Default duration fallback
      thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
    };
  } catch (e) {
    console.warn('oEmbed fetch failed, fallback to videoId:', e);
  }

  return {
    videoId,
    title: `YouTube Track (${videoId})`,
    artist: 'YouTube',
    duration: 180,
    thumbnailUrl: `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
  };
};

// Download direct audio stream with live progress callback
export const downloadAudioStream = async (
  urlOrId: string,
  onProgress: (percent: number, statusText: string, speed?: string, title?: string) => void
): Promise<{ blob: Blob; metadata: ExtractedVideoInfo }> => {
  const videoId = extractVideoId(urlOrId);
  if (!videoId) {
    throw new Error('Invalid YouTube URL format. Please paste a valid YouTube video link.');
  }

  const info = await fetchVideoInfo(videoId);
  onProgress(10, 'Fetching audio stream URL...', undefined, info.title);

  let audioUrl: string | null = null;

  // 1. Try Piped API instances
  for (const instance of PIPED_INSTANCES) {
    try {
      const streamRes = await axios.get(`${instance}/streams/${info.videoId}`, { timeout: 6000 });
      if (streamRes.data && streamRes.data.audioStreams && streamRes.data.audioStreams.length > 0) {
        const audioStreams = streamRes.data.audioStreams.sort(
          (a: any, b: any) => (b.bitrate || 0) - (a.bitrate || 0)
        );
        audioUrl = audioStreams[0].url;

        if (streamRes.data.title) info.title = streamRes.data.title;
        if (streamRes.data.uploader) info.artist = streamRes.data.uploader;
        if (streamRes.data.duration) info.duration = streamRes.data.duration;
        break;
      }
    } catch (e) {
      console.warn(`Piped instance ${instance} failed:`, e);
    }
  }

  // 2. Try Invidious API instances fallback
  if (!audioUrl) {
    for (const instance of INVIDIOUS_INSTANCES) {
      try {
        const invRes = await axios.get(`${instance}/api/v1/videos/${info.videoId}`, { timeout: 6000 });
        if (invRes.data && invRes.data.adaptiveFormats) {
          const audioFormats = invRes.data.adaptiveFormats.filter((f: any) =>
            f.type && f.type.startsWith('audio/')
          );
          if (audioFormats.length > 0) {
            audioUrl = audioFormats[0].url;
            if (invRes.data.title) info.title = invRes.data.title;
            if (invRes.data.author) info.artist = invRes.data.author;
            if (invRes.data.lengthSeconds) info.duration = parseInt(invRes.data.lengthSeconds, 10);
            break;
          }
        }
      } catch (e) {
        console.warn(`Invidious instance ${instance} failed:`, e);
      }
    }
  }

  // 3. Try Cobalt API instances fallback
  if (!audioUrl) {
    for (const instance of COBALT_INSTANCES) {
      try {
        const cobaltRes = await axios.post(
          `${instance}/api/json`,
          { url: `https://www.youtube.com/watch?v=${info.videoId}`, isAudioOnly: true },
          { headers: { 'Accept': 'application/json', 'Content-Type': 'application/json' }, timeout: 6000 }
        );
        if (cobaltRes.data && cobaltRes.data.url) {
          audioUrl = cobaltRes.data.url;
          break;
        }
      } catch (e) {
        console.warn(`Cobalt instance ${instance} failed:`, e);
      }
    }
  }

  if (!audioUrl) {
    throw new Error('No se pudo extraer el audio vía APIs públicas externas. Inicia el servidor de MusicBox (setup.bat) en tu PC para descargas 100% garantizadas.');
  }

  onProgress(35, 'Downloading audio data...', undefined, info.title);

  // Download binary audio data
  const startTime = Date.now();
  const audioRes = await axios.get(audioUrl, {
    responseType: 'blob',
    onDownloadProgress: (progressEvent) => {
      if (progressEvent.total) {
        const percentCompleted = Math.round(35 + (progressEvent.loaded * 60) / progressEvent.total);
        const elapsedSecs = (Date.now() - startTime) / 1000;
        const speedKb = elapsedSecs > 0 ? Math.round(progressEvent.loaded / 1024 / elapsedSecs) : 0;
        const speedText = speedKb > 1024 ? `${(speedKb / 1024).toFixed(1)} MB/s` : `${speedKb} KB/s`;

        onProgress(percentCompleted, 'Downloading audio data...', speedText, info.title);
      } else {
        onProgress(65, 'Downloading audio data...', undefined, info.title);
      }
    },
  });

  onProgress(95, 'Saving audio to offline device storage...', undefined, info.title);

  return {
    blob: audioRes.data,
    metadata: info,
  };
};

export const fetchPlaylistTitle = async (url: string): Promise<string> => {
  try {
    const listMatch = url.match(/list=([a-zA-Z0-9_-]+)/);
    if (!listMatch) return 'YouTube Playlist';
    const listId = listMatch[1];

    const cleanTitle = (t: string) => {
      return t.replace(/^(Album|Álbum)\s*-\s*/i, '').trim();
    };

    // 1. Try Piped API
    try {
      const res = await axios.get(`https://api.piped.private.coffee/playlists/${listId}`, { timeout: 3500 });
      if (res.data && res.data.name) {
        return cleanTitle(res.data.name);
      }
    } catch (e) { }

    // 2. Try Noembed API
    try {
      const res = await axios.get(`https://noembed.com/embed?url=https://www.youtube.com/playlist?list=${listId}`, { timeout: 3500 });
      if (res.data && res.data.title) {
        return cleanTitle(res.data.title);
      }
    } catch (e) { }
  } catch (e) {
    console.warn('Failed to fetch playlist title:', e);
  }

  return 'YouTube Playlist';
};

export const youtubeService = {
  extractVideoId,
  fetchVideoInfo,
  fetchPlaylistTitle,
  downloadAudioStream,
};
