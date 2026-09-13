import AsyncStorage from '@react-native-async-storage/async-storage';
import { useCallback, useEffect, useState } from 'react';
import { ActivityIndicator, Alert, FlatList, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { useMusicLibrary } from '@/components/music-library-context';
import { PlayerBar } from '@/components/player-bar';

type Playlist = {
  id: string;
  name: string;
  trackIds: string[];
};

const PLAYLISTS_STORAGE_KEY = 'music-player.playlists';

export default function PlaylistsScreen() {
  const { tracks, isScanning, permissionDenied, selectedIndex, status, playTrack } = useMusicLibrary();
  const [playlists, setPlaylists] = useState<Playlist[]>([]);
  const [isCreating, setIsCreating] = useState(false);
  const [selectedPlaylist, setSelectedPlaylist] = useState<Playlist | null>(null);
  const [playlistName, setPlaylistName] = useState('');
  const [selectedTrackIds, setSelectedTrackIds] = useState<string[]>([]);

  useEffect(() => {
    AsyncStorage.getItem(PLAYLISTS_STORAGE_KEY).then((storedPlaylists) => {
      if (!storedPlaylists) return;
      try {
        setPlaylists(JSON.parse(storedPlaylists) as Playlist[]);
      } catch {
        setPlaylists([]);
      }
    });
  }, []);

  const toggleTrack = (trackId: string) => {
    setSelectedTrackIds((currentIds) => currentIds.includes(trackId)
      ? currentIds.filter((id) => id !== trackId)
      : [...currentIds, trackId]);
  };

  const cancelCreation = () => {
    setIsCreating(false);
    setPlaylistName('');
    setSelectedTrackIds([]);
  };

  const createPlaylist = useCallback(async () => {
    const name = playlistName.trim();
    if (!name || selectedTrackIds.length === 0) return;

    const nextPlaylists = [...playlists, { id: `${Date.now()}`, name, trackIds: selectedTrackIds }];
    setPlaylists(nextPlaylists);
    await AsyncStorage.setItem(PLAYLISTS_STORAGE_KEY, JSON.stringify(nextPlaylists));
    cancelCreation();
  }, [playlistName, playlists, selectedTrackIds]);

  const deletePlaylist = () => {
    Alert.alert(
      'Delete Playlist',
      'Are you sure you want to delete this playlist?',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Delete',
          style: 'destructive',
          onPress: async () => {
            if (!selectedPlaylist) return;
            const nextPlaylists = playlists.filter((playlist) => playlist.id !== selectedPlaylist.id);
            setPlaylists(nextPlaylists);
            await AsyncStorage.setItem(PLAYLISTS_STORAGE_KEY, JSON.stringify(nextPlaylists));
            setSelectedPlaylist(null);
          },
        },
      ],
    );
  };

  const playPlaylistTrack = (trackId: string) => {
    const trackIndex = tracks.findIndex((track) => track.id === trackId);
    if (trackIndex >= 0) playTrack(trackIndex);
  };

  const selectedPlaylistTracks = selectedPlaylist
    ? selectedPlaylist.trackIds.map((trackId) => tracks.find((track) => track.id === trackId)).filter((track) => track !== undefined)
    : [];

  if (selectedPlaylist) {
    return (
      <SafeAreaView style={styles.container}>
        <View style={styles.header}>
          <View>
            <Text style={styles.eyebrow}>PLAYLIST</Text>
            <Text numberOfLines={1} style={styles.heading}>{selectedPlaylist.name}</Text>
          </View>
          <View style={styles.headerActions}>
            <Pressable onPress={deletePlaylist} accessibilityLabel="Delete playlist" style={styles.deleteButton}>
              <Text style={styles.deleteButtonText}>Delete Playlist</Text>
            </Pressable>
            <Pressable onPress={() => setSelectedPlaylist(null)} accessibilityLabel="Back to playlists" style={styles.secondaryButton}>
              <Text style={styles.secondaryButtonText}>Back</Text>
            </Pressable>
          </View>
        </View>
        {selectedPlaylistTracks.length === 0 ? (
          <View style={styles.emptyState}>
            <Text style={styles.emptyTitle}>No songs available</Text>
            <Text style={styles.emptyText}>These songs are no longer available on the device.</Text>
          </View>
        ) : (
          <FlatList
            data={selectedPlaylistTracks}
            keyExtractor={(item) => item.id}
            contentContainerStyle={styles.list}
            renderItem={({ item, index }) => (
              <Pressable onPress={() => playPlaylistTrack(item.id)} style={[styles.track, selectedIndex === tracks.findIndex((track) => track.id === item.id) && styles.selectedTrack]}>
                <Text style={styles.trackNumberText}>{String(index + 1).padStart(2, '0')}</Text>
                <View style={styles.trackInfo}>
                  <Text numberOfLines={1} style={styles.trackTitle}>{item.title.replace(/\.mp3$/i, '')}</Text>
                  <Text style={styles.trackMeta}>{Math.floor(item.duration / 60000)}:{Math.floor(item.duration / 1000 % 60).toString().padStart(2, '0')} · MP3</Text>
                </View>
                <Text style={styles.playGlyph}>{selectedIndex === tracks.findIndex((track) => track.id === item.id) && status.playing ? '||' : '>'}</Text>
              </Pressable>
            )}
          />
        )}
        <PlayerBar />
      </SafeAreaView>
    );
  }

  if (isCreating) {
    return (
      <SafeAreaView style={styles.container}>
        <View style={styles.header}>
          <View>
            <Text style={styles.eyebrow}>NEW PLAYLIST</Text>
            <Text style={styles.heading}>Create playlist</Text>
          </View>
          <View style={styles.headerActions}>
            <Pressable
              disabled={!playlistName.trim() || selectedTrackIds.length === 0}
              onPress={createPlaylist}
              style={[styles.primaryButton, (!playlistName.trim() || selectedTrackIds.length === 0) && styles.disabledButton]}>
              <Text style={styles.primaryButtonText}>Create</Text>
            </Pressable>
            <Pressable onPress={cancelCreation} accessibilityLabel="Cancel playlist creation" style={styles.secondaryButton}>
              <Text style={styles.secondaryButtonText}>Cancel</Text>
            </Pressable>
          </View>
        </View>
        <TextInput
          onChangeText={setPlaylistName}
          placeholder="Playlist name"
          placeholderTextColor="#71806f"
          style={styles.input}
          value={playlistName}
        />
        <Text style={styles.sectionTitle}>Choose songs ({selectedTrackIds.length})</Text>
        {isScanning ? (
          <View style={styles.emptyState}><ActivityIndicator color="#d6ff4b" /><Text style={styles.emptyText}>Scanning device...</Text></View>
        ) : permissionDenied ? (
          <View style={styles.emptyState}><Text style={styles.emptyTitle}>Music access is needed</Text><Text style={styles.emptyText}>Allow audio access to choose songs.</Text></View>
        ) : (
          <FlatList
            data={tracks}
            keyExtractor={(item) => item.id}
            contentContainerStyle={styles.list}
            renderItem={({ item }) => {
              const selected = selectedTrackIds.includes(item.id);
              return (
                <Pressable onPress={() => toggleTrack(item.id)} style={[styles.track, selected && styles.selectedTrack]}>
                  <Text style={[styles.checkbox, selected && styles.checkboxSelected]}>{selected ? '✓' : '+'}</Text>
                  <Text numberOfLines={1} style={styles.trackTitle}>{item.title.replace(/\.mp3$/i, '')}</Text>
                </Pressable>
              );
            }}
          />
        )}
        <PlayerBar />
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={styles.container}>
      <View style={styles.header}>
        <View>
          <Text style={styles.eyebrow}>YOUR COLLECTION</Text>
          <Text style={styles.heading}>Playlists</Text>
        </View>
        <Pressable onPress={() => setIsCreating(true)} style={styles.primaryButton}>
          <Text style={styles.primaryButtonText}>Create Playlist</Text>
        </Pressable>
      </View>
      {playlists.length === 0 ? (
        <View style={styles.emptyState}>
          <Text style={styles.emptyTitle}>No playlists yet</Text>
          <Text style={styles.emptyText}>Create a playlist from your MP3 library.</Text>
        </View>
      ) : (
        <FlatList
          data={playlists}
          keyExtractor={(item) => item.id}
          contentContainerStyle={styles.list}
          renderItem={({ item }) => (
            <Pressable onPress={() => setSelectedPlaylist(item)} accessibilityLabel={`Open playlist ${item.name}`} style={styles.playlist}>
              <Text style={styles.playlistName}>{item.name}</Text>
              <Text style={styles.playlistMeta}>{item.trackIds.length} {item.trackIds.length === 1 ? 'song' : 'songs'}</Text>
              <Text style={styles.openGlyph}>›</Text>
            </Pressable>
          )}
        />
      )}
      <PlayerBar />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: { backgroundColor: '#101310', flex: 1 },
  header: { alignItems: 'flex-end', flexDirection: 'row', justifyContent: 'space-between', paddingBottom: 20, paddingHorizontal: 22, paddingTop: 24 },
  headerActions: { alignItems: 'center', flexDirection: 'row', gap: 8 },
  eyebrow: { color: '#d6ff4b', fontSize: 11, fontWeight: '700', letterSpacing: 2 },
  heading: { color: '#f4f5ed', fontSize: 36, fontWeight: '800', marginTop: 5 },
  input: { backgroundColor: '#182018', borderColor: '#3c463b', borderRadius: 8, borderWidth: 1, color: '#f4f5ed', fontSize: 17, marginHorizontal: 22, paddingHorizontal: 14, paddingVertical: 12 },
  sectionTitle: { color: '#f4f5ed', fontSize: 16, fontWeight: '700', marginHorizontal: 22, marginTop: 24 },
  list: { paddingBottom: 110, paddingHorizontal: 16, paddingTop: 12 },
  track: { alignItems: 'center', borderBottomColor: '#242b24', borderBottomWidth: 1, flexDirection: 'row', minHeight: 58, paddingHorizontal: 8 },
  trackNumberText: { color: '#6b7868', fontSize: 12, fontWeight: '700', textAlign: 'center', width: 40 },
  trackInfo: { flex: 1, paddingRight: 12 },
  trackMeta: { color: '#798578', fontSize: 12, marginTop: 5 },
  playGlyph: { color: '#d6ff4b', fontSize: 16, fontWeight: '800', padding: 12 },
  selectedTrack: { backgroundColor: '#1b241a' },
  checkbox: { color: '#d6ff4b', fontSize: 22, fontWeight: '800', textAlign: 'center', width: 36 },
  checkboxSelected: { color: '#d6ff4b' },
  trackTitle: { color: '#eef0e7', flex: 1, fontSize: 15, fontWeight: '600' },
  primaryButton: { alignItems: 'center', backgroundColor: '#d6ff4b', borderRadius: 8, justifyContent: 'center', minHeight: 40, paddingHorizontal: 14 },
  primaryButtonText: { color: '#101310', fontSize: 13, fontWeight: '800' },
  secondaryButton: { borderColor: '#3c463b', borderRadius: 8, borderWidth: 1, paddingHorizontal: 12, paddingVertical: 9 },
  secondaryButtonText: { color: '#d6ff4b', fontSize: 13, fontWeight: '700' },
  deleteButton: { borderColor: '#7a4039', borderRadius: 8, borderWidth: 1, paddingHorizontal: 12, paddingVertical: 9 },
  deleteButtonText: { color: '#ff8f7d', fontSize: 13, fontWeight: '700' },
  disabledButton: { opacity: 0.45 },
  emptyState: { alignItems: 'center', flex: 1, justifyContent: 'center', paddingHorizontal: 32 },
  emptyTitle: { color: '#eef0e7', fontSize: 18, fontWeight: '700', marginBottom: 8 },
  emptyText: { color: '#8d998b', fontSize: 14, textAlign: 'center' },
  playlist: { backgroundColor: '#182018', borderBottomColor: '#34402f', borderBottomWidth: 1, paddingHorizontal: 16, paddingVertical: 18 },
  playlistName: { color: '#f4f5ed', fontSize: 17, fontWeight: '700' },
  playlistMeta: { color: '#8d998b', fontSize: 12, marginTop: 5 },
  openGlyph: { color: '#d6ff4b', fontSize: 28, position: 'absolute', right: 16, top: 18 },
});