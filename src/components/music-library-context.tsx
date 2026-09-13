import * as MediaLibrary from 'expo-media-library';
import { useAudioPlayer, useAudioPlayerStatus } from 'expo-audio';
import { createContext, PropsWithChildren, useCallback, useContext, useEffect, useState } from 'react';

export type Track = {
  id: string;
  title: string;
  uri: string;
  duration: number;
};

type MusicLibraryContextValue = {
  tracks: Track[];
  isScanning: boolean;
  permissionDenied: boolean;
  scanMusic: () => Promise<void>;
  selectedIndex: number;
  selectedTrack: Track | undefined;
  status: ReturnType<typeof useAudioPlayerStatus>;
  repeatMode: RepeatMode;
  playTrack: (index: number) => void;
  togglePlayback: () => void;
  seekBy: (seconds: number) => void;
  seekTo: (seconds: number) => void;
  cycleRepeatMode: () => void;
};

export type RepeatMode = 'one' | 'all' | 'off';

const MusicLibraryContext = createContext<MusicLibraryContextValue | null>(null);

export function MusicLibraryProvider({ children }: PropsWithChildren) {
  const [tracks, setTracks] = useState<Track[]>([]);
  const [isScanning, setIsScanning] = useState(true);
  const [permissionDenied, setPermissionDenied] = useState(false);
  const [selectedIndex, setSelectedIndex] = useState(-1);
  const [repeatMode, setRepeatMode] = useState<RepeatMode>('off');
  const player = useAudioPlayer(null, { updateInterval: 250 });
  const status = useAudioPlayerStatus(player);
  const selectedTrack = selectedIndex >= 0 ? tracks[selectedIndex] : undefined;

  const scanMusic = useCallback(async () => {
    setIsScanning(true);
    const permission = await MediaLibrary.requestPermissionsAsync(false, ['audio']);
    if (!permission.granted) {
      setPermissionDenied(true);
      setIsScanning(false);
      return;
    }

    setPermissionDenied(false);
    const assets = await new MediaLibrary.Query()
      .eq(MediaLibrary.AssetField.MEDIA_TYPE, MediaLibrary.MediaType.AUDIO)
      .limit(1000)
      .exe();
    const nextTracks = (await Promise.all(assets.map(async (asset) => {
      const title = await asset.getFilename();
      if (!title.toLowerCase().endsWith('.mp3')) return null;
      return {
        id: asset.id,
        title,
        uri: await asset.getUri(),
        duration: (await asset.getDuration()) ?? 0,
      };
    }))).filter((track): track is Track => track !== null);

    nextTracks.sort((first, second) => first.title.localeCompare(second.title));
    setTracks(nextTracks);
    setIsScanning(false);
  }, []);

  useEffect(() => {
    scanMusic();
  }, [scanMusic]);

  const playTrack = useCallback((index: number) => {
    const track = tracks[index];
    if (!track) return;
    setSelectedIndex(index);
    player.replace({ uri: track.uri, name: track.title });
    player.setActiveForLockScreen(true, {
      title: track.title.replace(/\.mp3$/i, ''),
      artist: 'Music Player',
    }, { showSeekBackward: true, showSeekForward: true });
    player.play();
  }, [player, tracks]);

  useEffect(() => {
    if (!status.didJustFinish || selectedIndex < 0 || tracks.length === 0) return;

    if (repeatMode === 'one') {
      playTrack(selectedIndex);
    } else if (selectedIndex < tracks.length - 1) {
      playTrack(selectedIndex + 1);
    } else if (repeatMode === 'all') {
      playTrack(0);
    }
  }, [playTrack, repeatMode, selectedIndex, status.didJustFinish, tracks.length]);

  const togglePlayback = () => {
    if (!selectedTrack) return;
    if (status.playing) player.pause();
    else player.play();
  };

  const seekBy = (seconds: number) => {
    player.seekTo(Math.max(0, Math.min(status.duration, status.currentTime + seconds)));
  };

  const seekTo = (seconds: number) => {
    player.seekTo(Math.max(0, Math.min(status.duration, seconds)));
  };

  const cycleRepeatMode = () => {
    setRepeatMode((currentMode) => {
      if (currentMode === 'off') return 'one';
      if (currentMode === 'one') return 'all';
      return 'off';
    });
  };

  return (
    <MusicLibraryContext.Provider value={{ tracks, isScanning, permissionDenied, scanMusic, selectedIndex, selectedTrack, status, repeatMode, playTrack, togglePlayback, seekBy, seekTo, cycleRepeatMode }}>
      {children}
    </MusicLibraryContext.Provider>
  );
}

export function useMusicLibrary() {
  const context = useContext(MusicLibraryContext);
  if (!context) throw new Error('useMusicLibrary must be used inside MusicLibraryProvider');
  return context;
}