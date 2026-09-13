import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';

type MusicSearchHeaderProps = {
  isSearching: boolean;
  searchQuery: string;
  onChangeSearchQuery: (query: string) => void;
  onOpenSearch: () => void;
  onCloseSearch: () => void;
  onRefresh: () => void;
};

export function MusicSearchHeader({
  isSearching,
  searchQuery,
  onChangeSearchQuery,
  onOpenSearch,
  onCloseSearch,
  onRefresh,
}: MusicSearchHeaderProps) {
  if (isSearching) {
    return (
      <View style={styles.searchHeader}>
        <TextInput
          autoFocus
          onChangeText={onChangeSearchQuery}
          placeholder="Search songs"
          placeholderTextColor="#71806f"
          style={styles.searchInput}
          value={searchQuery}
        />
        <Pressable onPress={onCloseSearch} accessibilityLabel="Close search" style={styles.iconButton}>
          <Text style={styles.closeText}>×</Text>
        </Pressable>
      </View>
    );
  }

  return (
    <View style={styles.header}>
      <View>
        <View style={styles.eyebrowRow}>
          <Text style={styles.eyebrow}>OFFLINE LIBRARY</Text>
          <Pressable onPress={onRefresh} accessibilityLabel="Refresh music library" style={styles.refreshButton}>
            <Text style={styles.refreshText}>↻</Text>
          </Pressable>
        </View>
        <Text style={styles.heading}>My music</Text>
      </View>
      <Pressable onPress={onOpenSearch} accessibilityLabel="Search music" style={styles.iconButton}>
        <Text style={styles.searchText}>⌕</Text>
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  header: { alignItems: 'flex-end', flexDirection: 'row', justifyContent: 'space-between', paddingBottom: 16, paddingHorizontal: 22, paddingTop: 24 },
  eyebrow: { color: '#d6ff4b', fontSize: 11, fontWeight: '700', letterSpacing: 2 },
  eyebrowRow: { alignItems: 'center', flexDirection: 'row', gap: 6 },
  heading: { color: '#f4f5ed', fontSize: 36, fontWeight: '800', marginTop: 5 },
  iconButton: { alignItems: 'center', justifyContent: 'center', minHeight: 38, minWidth: 38 },
  searchText: { color: '#d6ff4b', fontSize: 29, fontWeight: '700', lineHeight: 32 },
  refreshButton: { alignItems: 'center', justifyContent: 'center', minHeight: 24, minWidth: 24 },
  refreshText: { color: '#d6ff4b', fontSize: 22, fontWeight: '700' },
  searchHeader: { alignItems: 'center', flexDirection: 'row', paddingBottom: 16, paddingHorizontal: 22, paddingTop: 24 },
  searchInput: { backgroundColor: '#182018', borderColor: '#3c463b', borderRadius: 8, borderWidth: 1, color: '#f4f5ed', flex: 1, fontSize: 18, paddingHorizontal: 14, paddingVertical: 10 },
  closeText: { color: '#d6ff4b', fontSize: 28, lineHeight: 32 },
});