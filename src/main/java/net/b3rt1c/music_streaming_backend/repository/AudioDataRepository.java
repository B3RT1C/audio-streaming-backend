package net.b3rt1c.music_streaming_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import net.b3rt1c.music_streaming_backend.model.AudioData;

public interface AudioDataRepository extends JpaRepository<AudioData, Integer> {
    /** Next tracks waiting for loudness analysis: shortest first, so long DJ sets and compilations go last. */
    @Query("select a.id from AudioData a where a.stored = true and a.loudnessAnalyzedAt is null order by a.durationSeconds asc nulls last, a.id asc")
    List<Integer> findLoudnessPending(org.springframework.data.domain.Pageable page);

    @Query("select count(a) from AudioData a where a.stored = true and a.loudnessAnalyzedAt is null")
    long countLoudnessPending();

    @Query("select count(a) from AudioData a where a.loudnessAnalyzedAt is not null and a.loudnessLufs is null")
    long countLoudnessFailed();

    @Query("select count(a) from AudioData a where a.loudnessLufs is not null")
    long countLoudnessAnalyzed();

    @Query("select a from AudioData a left join fetch a.tags order by a.id asc")
    List<AudioData> findAllWithTags();

    @Query("select a.id from AudioData a order by a.id asc")
    List<Integer> findIds();

    boolean existsByContentHash(String contentHash);

    boolean existsByOriginalPath(String originalPath);

    long countByArtist(String artist);

    @Query("select a.artist, count(a) from AudioData a where a.artist is not null group by a.artist")
    List<Object[]> countGroupedByArtist();

    @Query("select t.id, count(a) from AudioData a join a.tags t group by t.id")
    List<Object[]> countByTag();
}
