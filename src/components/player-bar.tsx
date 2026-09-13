import { LayoutChangeEvent, Pressable, StyleSheet, Text, View } from 'react-native';
import { useState } from 'react';

import { useMusicLibrary } from '@/components/music-library-context';

function formatTime(seconds: number) {
  if (!Number.isFinite(seconds) || seconds < 0) return '0:00';
  return `${Math.floor(seconds / 60)}:${Math.floor(seconds % 60).toString().padStart(2, '0')}`;
}

export function PlayerBar() {
  const { tracks, selectedIndex, selectedTrack, status, repeatMode, playTrack, togglePlayback, seekBy, seekTo, cycleRepeatMode } = useMusicLibrary();
  const [progressWidth, setProgressWidth] = useState(0);
  const repeatLabel = repeatMode === 'one' ? 'Repeat One' : repeatMode === 'all' ? 'Repeat All' : 'Repeat Off';

  const seekFromTouch = (locationX: number) => {
    if (!progressWidth || !status.duration) return;
    seekTo((Math.max(0, Math.min(progressWidth, locationX)) / progressWidth) * status.duration);
  };

  const handleProgressLayout = (event: LayoutChangeEvent) => {
    setProgressWidth(event.nativeEvent.layout.width);
  };

  return (
    <View style={styles.playerBar}>
      <View
        onLayout={handleProgressLayout}
        onResponderGrant={(event) => seekFromTouch(event.nativeEvent.locationX)}
        onResponderMove={(event) => seekFromTouch(event.nativeEvent.locationX)}
        onResponderRelease={(event) => seekFromTouch(event.nativeEvent.locationX)}
        onStartShouldSetResponder={() => Boolean(status.duration)}
        style={styles.progressTrack}>
        <View style={[styles.progress, { width: `${status.duration ? (status.currentTime / status.duration) * 100 : 0}%` }]} />
      </View>
      <View style={styles.nowPlaying}>
        <View style={styles.nowPlayingInfo}>
          <Text numberOfLines={1} style={styles.nowPlayingTitle}>{selectedTrack?.title.replace(/\.mp3$/i, '') ?? 'Choose a song'}</Text>
          <Text style={styles.time}>{formatTime(status.currentTime)} / {formatTime(status.duration)}</Text>
        </View>
        <View style={styles.controls}>
          <Pressable onPress={() => selectedIndex > 0 && playTrack(selectedIndex - 1)} disabled={selectedIndex <= 0}><Text style={[styles.control, selectedIndex <= 0 && styles.disabled]}>|&lt;</Text></Pressable>
          <Pressable onPress={togglePlayback} disabled={!selectedTrack} style={styles.mainControl}><Text style={styles.mainGlyph}>{status.playing ? '||' : '>'}</Text></Pressable>
          <Pressable onPress={() => selectedIndex < tracks.length - 1 && playTrack(selectedIndex + 1)} disabled={selectedIndex < 0 || selectedIndex >= tracks.length - 1}><Text style={[styles.control, (selectedIndex < 0 || selectedIndex >= tracks.length - 1) && styles.disabled]}>|&gt;</Text></Pressable>
        </View>
      </View>
      <View style={styles.seekControls}>
        <Pressable onPress={() => seekBy(-10)}><Text style={styles.seekText}>-10 sec</Text></Pressable>
        <Pressable onPress={() => seekBy(10)}><Text style={styles.seekText}>+10 sec</Text></Pressable>
        <Pressable onPress={cycleRepeatMode} accessibilityLabel={repeatLabel} style={[styles.repeatButton, repeatMode !== 'off' && styles.repeatButtonActive]}>
          <Text style={[styles.repeatGlyph, repeatMode !== 'off' && styles.repeatGlyphActive]}>↻↺</Text>
          {repeatMode === 'one' && <Text style={styles.repeatOne}>1</Text>}
        </Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  playerBar: { backgroundColor: '#182018', borderTopColor: '#34402f', borderTopWidth: 1, bottom: 0, left: 0, paddingHorizontal: 18, paddingTop: 10, position: 'absolute', right: 0 },
  progressTrack: { backgroundColor: '#3d4939', height: 18, justifyContent: 'center', overflow: 'hidden', width: '100%' },
  progress: { backgroundColor: '#d6ff4b', height: 4, position: 'absolute', left: 0 },
  nowPlaying: { alignItems: 'center', flexDirection: 'row', justifyContent: 'space-between', paddingVertical: 12 },
  nowPlayingInfo: { flex: 1, paddingRight: 8 },
  nowPlayingTitle: { color: '#f4f5ed', fontSize: 14, fontWeight: '700' },
  time: { color: '#879384', fontSize: 11, marginTop: 4 },
  controls: { alignItems: 'center', flexDirection: 'row', gap: 14 },
  control: { color: '#d6ff4b', fontSize: 17, fontWeight: '800', padding: 5 },
  mainControl: { alignItems: 'center', backgroundColor: '#d6ff4b', borderRadius: 24, height: 46, justifyContent: 'center', width: 46 },
  mainGlyph: { color: '#101310', fontSize: 17, fontWeight: '900' },
  disabled: { color: '#536050' },
  seekControls: { flexDirection: 'row', justifyContent: 'center', gap: 24, paddingBottom: 10 },
  seekText: { color: '#8f9c8b', fontSize: 12, fontWeight: '600', padding: 4 },
  repeatButton: { alignItems: 'center', borderColor: '#536050', borderRadius: 15, borderWidth: 1, height: 30, justifyContent: 'center', marginLeft: 4, position: 'relative', width: 42 },
  repeatButtonActive: { backgroundColor: '#d6ff4b', borderColor: '#d6ff4b' },
  repeatGlyph: { color: '#8f9c8b', fontSize: 15, fontWeight: '800', letterSpacing: -3 },
  repeatGlyphActive: { color: '#101310' },
  repeatOne: { color: '#101310', fontSize: 9, fontWeight: '900', position: 'absolute', right: 9, top: 4 },
});