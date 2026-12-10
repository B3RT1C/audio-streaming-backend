Feature: API smoke

  The library answers over HTTP with an empty catalog, and a missing song
  does not pretend to belong to any playlist.

  Background:
    * url karate.properties['baseUrl']

  Scenario: empty catalog
    Given path 'audios'
    When method get
    Then status 200
    And match response == []

    Given path 'playlists'
    When method get
    Then status 200
    And match response == []

  Scenario: create a playlist
    Given path 'playlists'
    And request { name: 'Humo' }
    When method post
    Then status 201
    And match response.name == 'Humo'
    And match response.itemCount == 0

    Given path 'playlists'
    When method get
    Then status 200
    And match response[*].name contains 'Humo'

  Scenario: playlists of a missing song
    Given path 'audios', 999999, 'playlists'
    When method get
    Then status 404

  Scenario: a missing playlist and a blank name
    Given path 'playlists', 999999
    When method get
    Then status 404
    And match response.code == 'NOT_FOUND'

    Given path 'playlists'
    And request { name: '   ' }
    When method post
    Then status 400
    And match response.code == 'INVALID_NAME'

  Scenario: artists, tags and the system tag types
    Given path 'artists'
    When method get
    Then status 200
    And match response == []

    Given path 'tags'
    When method get
    Then status 200
    And match response == []

    Given path 'tag-types'
    When method get
    Then status 200
    And match response[*].key contains ['artist', 'genre', 'album', 'year', 'language', 'free']

  Scenario: listening stats on an empty library
    Given path 'stats', 'summary'
    When method get
    Then status 200
    And match response.plays == 0
    And match response.listenedSeconds == 0

    Given path 'stats', 'top'
    And param kind = 'audio'
    When method get
    Then status 200
    And match response == []

    Given path 'stats', 'top'
    When method get
    Then status 400
    And match response.code == 'INVALID_QUERY'

    Given path 'stats', 'recent'
    When method get
    Then status 200
    And match response == []

    Given path 'loudness', 'status'
    When method get
    Then status 200
    And match response == { analyzed: 0, failed: 0, pending: 0 }

  Scenario: discover reports that nothing is connected
    Given path 'discover', 'setup'
    When method get
    Then status 200
    And match response == { spotify: false, youtube: false, soundcloud: false, spotifyLogin: false, youtubeLogin: false, soundcloudLogin: false }

    Given path 'discover', 'search'
    And param q = 'noche'
    When method get
    Then status 200
    And match response.items == []
    And match response.sources[*].configured == [false, false, false]

    * configure followRedirects = false
    Given path 'discover', 'connect', 'spotify'
    And param returnTo = 'http://127.0.0.1:4210/?view=more'
    When method get
    Then status 302
    And match responseHeaders['Location'][0] contains 'accounts.spotify.com'

    Given path 'discover', 'connect', 'spotify'
    And param returnTo = 'https://evil.example/steal'
    When method get
    Then status 400
    And match response.code == 'INVALID_QUERY'
