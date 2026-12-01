# Changelog

## 0.5.8

- Archivar canciones: migración `V7` añade `audio_data.archived` (boolean, false por defecto; no cambia datos existentes). `PATCH /audios/{id}` acepta `archived` (true/false; otro valor da 400) y las respuestas de canciones lo incluyen. La canción sigue en la biblioteca; la web la deja fuera de las colas.

## 0.5.7

- `GET /stats/recent?limit=` (20 por defecto, máximo 100): canciones distintas con alguna escucha contada, de la más reciente a la más antigua, con `id`, `name`, `secondaryName` (artista) y `lastPlayedAt`. La web lo usa para «Escuchado hace poco» en todos los dispositivos.

## 0.5.6

- Volumen igualado: migración `V6` con `loudness_lufs`, `true_peak_db` y `loudness_analyzed_at` en `audio_data`. Un hilo en segundo plano (prioridad baja, una canción cada vez, pausa de 1,5 s) mide el volumen de cada canción con `ffmpeg -af ebur128=peak=true` (EBU R128). Los archivos solo se leen, nunca se modifican. Empieza por las más cortas, así que las sesiones DJ y recopilaciones largas van al final, y si se reinicia sigue donde iba (pendientes = sin `loudness_analyzed_at`). Un fallo se marca para no reintentarlo sin fin.
- `GET /audios` y las canciones de playlists incluyen `loudnessLufs` y `truePeakDb` (null mientras no se ha medido).
- `GET /loudness/status` devuelve `analyzed`, `failed` y `pending`.
- Configuración: `LOUDNESS_ENABLED` (true), `FFMPEG_PATH` (`ffmpeg`), `LOUDNESS_PAUSE_MILLIS` (1500).

## 0.5.5

- `POST /plays` con un `clientEventId` ya guardado y la misma canción: si trae más `listenedSeconds`, amplía la escucha (y recalcula `counted`/`completed`) en vez de ignorarla. El cliente manda un parcial al ocultar la página y el definitivo al acabar; antes se quedaba el parcial y casi ninguna escucha llegaba a contar. Un reenvío más corto o de otra canción no cambia nada.

## 0.5.4

- Las playlists incluyen `coverAudioId` (la primera canción) en `GET /playlists` y en cada playlist, para que los clientes usen su carátula como portada. No aparece si la playlist está vacía.

## 0.5.3

- Una ruta que no existe responde 404 `NOT_FOUND` y un método no admitido 405 `METHOD_NOT_ALLOWED` con cabecera `Allow`, en vez de 500 genérico. Un id no numérico (`/audios/abc`) da 400 `INVALID_QUERY` y un Content-Type no admitido 415.

## 0.5.2

- `GET /audios/{id}/cover?size=N` (32–1024) devuelve una miniatura JPEG que cabe en N×N, para las listas. Sin `size`, la imagen original. Si la portada ya es pequeña o no se puede decodificar, se devuelve tal cual.

## 0.5.1

- `GET /audios/{id}/cover` devuelve la imagen incrustada en el fichero (ID3 APIC, `covr` de MP4, imagen de FLAC/Vorbis) con `Cache-Control: max-age=604800, private`, o 404 si no tiene. No se guarda ni se modifica nada.
- Las respuestas JSON se comprimen con gzip (`HTTP_COMPRESSION=false` lo desactiva). El listado completo de la biblioteca pasa de varios MB a una fracción. El audio no se comprime.

## 0.5.0

- `POST /plays` registra una escucha. `listenedSeconds` se recorta a la duración más un margen si la duración se conoce. Cuenta cuando llega al mínimo configurable o, si la canción es más corta, a la fracción de su duración. Un `clientEventId` repetido devuelve el evento ya guardado.
- `DELETE /plays/{id}` borra un evento erróneo.
- `GET /stats/summary`, `GET /stats/top` y `GET /stats/timeline` exponen totales, rankings de canciones, artistas, etiquetas y playlists, y la serie por día, mes y año. Las fechas se interpretan en Europe/Madrid. Las estadísticas son de la instancia: no hay `user_id`.

## 0.4.1

- Tipos de etiqueta. Los de sistema (`artist`, `genre`, `album`, `year`, `language`, `free`) no se renombran ni se borran. El usuario puede crear tipos propios, renombrarlos y borrarlos; al borrarlos se borran sus etiquetas.
- Las etiquetas que ya existían pasan al tipo `free`. La unicidad pasa a ser por tipo y nombre, sin distinguir mayúsculas.
- `genre`, `album` y `year` se derivan de la canción. No se asignan ni se quitan a mano. `artist` no se duplica como etiqueta: el filtro usa la tabla de artistas. `language` se asigna a mano.
- `POST /admin/tags/rebuild-system` recalcula género, año y las etiquetas derivadas leyendo los ficheros. No modifica título, título secundario ni artista. Se puede repetir.
- `GET /audios` acepta `f` repetible (`artista:`, `género:`, `álbum:`, `año:` con rango, `idioma:`, `playlist:`, un tipo de usuario, o una etiqueta libre). Se combina con los filtros de 0.4.0.
- `GET /filter/suggest` autocompleta valores de todos los tipos, artistas y playlists.
- Columnas nuevas `genre` y `year` en `audio_data`, más índices para buscar por tipo de etiqueta y por año.

## 0.4.0

- Filtros de canciones por `title`, `artist`, `tag`, `artistTag` y `playlistTag`, combinados con AND.
- `shuffle` con `seed` opcional.
- `q` y `tag` en `GET /artists` y `GET /playlists`.
