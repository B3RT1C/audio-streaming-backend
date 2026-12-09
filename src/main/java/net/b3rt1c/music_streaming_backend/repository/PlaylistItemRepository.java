package net.b3rt1c.music_streaming_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import net.b3rt1c.music_streaming_backend.model.PlaylistItem;

public interface PlaylistItemRepository extends JpaRepository<PlaylistItem, Integer> {
    long deleteByAudio_Id(Integer audioId);

    @Query("select i.playlist.id, count(i) from PlaylistItem i group by i.playlist.id")
    List<Object[]> countByPlaylist();

    @Query("select i.playlist.id, i.audio.id from PlaylistItem i where i.position = "
        + "(select min(j.position) from PlaylistItem j where j.playlist = i.playlist)")
    List<Object[]> findFirstAudioIds();

    @Query("select i.playlist.id, i.audio.id from PlaylistItem i")
    List<Object[]> findPlaylistAndAudioIds();

    @Query("select i.playlist.id from PlaylistItem i where i.audio.id = :audioId order by i.playlist.id")
    List<Integer> findPlaylistIdsByAudioId(@Param("audioId") Integer audioId);
}
