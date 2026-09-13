import {
  requestNotificationPermissionsAsync,
  setAudioModeAsync,
} from 'expo-audio';
import { useEffect, useState } from 'react';
import { ActivityIndicator, FlatList, Platform, Pressable, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { MusicSearchHeader } from '@/components/music-search-header';
import { useMusicLibrary } from '@/components/music-library-context';
import { PlayerBar } from '@/components/player-bar';

function formatTime(seconds: number) {
  if (!Number.isFinite(seconds) || seconds < 0) return '0:00';
  return `${Math.floor(seconds / 60)}:${Math.floor(seconds % 60).toString().padStart(2, '0')}`;
}

export default function HomeScreen() {
  const [isSearching, setIsSearching] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const { tracks, isScanning, permissionDenied, scanMusic, selectedIndex, status, playTrack } = useMusicLibrary();
  const filteredTracks = tracks.filter((track) => track.title.toLowerCase().includes(searchQuery.trim().toLowerCase()));

  useEffect(() => {
    setAudioModeAsync({
      playsInSilentMode: true,
      shouldPlayInBackground: true,
      interruptionMode: 'doNotMix',
    });
    if (Platform.OS === 'android') requestNotificationPermissionsAsync();
  }, []);

  const closeSearch = () => {
    setIsSearching(false);
    setSearchQuery('');
  };

  return (
    <SafeAreaView style={styles.container}>
      <MusicSearchHeader
        isSearching={isSearching}
        onChangeSearchQuery={setSearchQuery}
        onCloseSearch={closeSearch}
        onOpenSearch={() => setIsSearching(true)}
        onRefresh={scanMusic}
        searchQuery={searchQuery}
      />

      {permissionDenied ? (
        <View style={styles.emptyState}>
          <Text style={styles.emptyTitle}>Music access is needed</Text>
          <Text style={styles.emptyText}>Allow audio access to scan MP3 files on this device.</Text>
        </View>
      ) : isScanning ? (
        <View style={styles.emptyState}><ActivityIndicator color="#d6ff4b" /><Text style={styles.emptyText}>Scanning device...</Text></View>
      ) : tracks.length === 0 ? (
        <View style={styles.emptyState}>
          <Text style={styles.emptyTitle}>No MP3 files found</Text>
          <Text style={styles.emptyText}>Download an MP3, then refresh the library.</Text>
        </View>
      ) : filteredTracks.length === 0 ? (
        <View style={styles.emptyState}>
          <Text style={styles.emptyTitle}>No matching songs</Text>
          <Text style={styles.emptyText}>Try a different search.</Text>
        </View>
      ) : (
        <FlatList
          data={filteredTracks}
          keyExtractor={(item) => item.id}
          contentContainerStyle={styles.list}
          renderItem={({ item, index }) => {
            const trackIndex = tracks.findIndex((track) => track.id === item.id);
            return (
              <Pressable onPress={() => playTrack(trackIndex)} style={[styles.track, trackIndex === selectedIndex && styles.activeTrack]}>
                <View style={styles.trackNumber}><Text style={styles.trackNumberText}>{String(index + 1).padStart(2, '0')}</Text></View>
                <View style={styles.trackInfo}>
                  <Text numberOfLines={1} style={styles.trackTitle}>{item.title.replace(/\.mp3$/i, '')}</Text>
                  <Text style={styles.trackMeta}>{formatTime(item.duration / 1000)} · MP3</Text>
                </View>
                <Text style={styles.playGlyph}>{trackIndex === selectedIndex && status.playing ? '||' : '>'}</Text>
              </Pressable>
            );
          }}
        />
      )}

      <PlayerBar />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#101310' },
  list: { paddingHorizontal: 16, paddingBottom: 190 },
  track: { alignItems: 'center', borderBottomColor: '#242b24', borderBottomWidth: 1, flexDirection: 'row', minHeight: 70, paddingHorizontal: 7 },
  activeTrack: { backgroundColor: '#1b241a', borderRadius: 8 },
  trackNumber: { alignItems: 'center', width: 40 },
  trackNumberText: { color: '#6b7868', fontSize: 12, fontWeight: '700' },
  trackInfo: { flex: 1, paddingRight: 12 },
  trackTitle: { color: '#eef0e7', fontSize: 16, fontWeight: '600' },
  trackMeta: { color: '#798578', fontSize: 12, marginTop: 5 },
  playGlyph: { color: '#d6ff4b', fontSize: 16, fontWeight: '800', padding: 12 },
  emptyState: { alignItems: 'center', flex: 1, justifyContent: 'center', paddingHorizontal: 32 },
  emptyTitle: { color: '#eef0e7', fontSize: 18, fontWeight: '700', marginBottom: 8 },
  emptyText: { color: '#8d998b', fontSize: 14, textAlign: 'center' },
});

