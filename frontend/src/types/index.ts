export interface Track {
  id: string; // YouTube Video ID
  title: string;
  artist: string;
  album?: string;
  year?: string;
  duration?: number;
  file_path: string;
  thumbnail_path?: string;
  bitrate?: number;
  downloaded_at: string;
}

export interface Playlist {
  id: string;
  name: string;
  description?: string;
  source_url?: string;
  created_at: string;
  track_count: number;
  track_ids?: string[];
}

export interface DownloadProgress {
  task_id: string;
  video_id?: string;
  playlist_id?: string;
  title?: string;
  status: 'extracting' | 'downloading' | 'converting' | 'tagging' | 'processing' | 'completed' | 'error' | 'warning' | 'already_downloaded' | 'playlist_completed';
  progress: number; // 0-100
  speed?: string;
  eta?: string;
  error?: string;
  message?: string;
}

export interface FFmpegStatus {
  ffmpeg_installed: boolean;
  ffmpeg_path?: string;
  ffprobe_path?: string;
  install_instructions: {
    windows: string;
    linux: string;
    macos: string;
  };
}
