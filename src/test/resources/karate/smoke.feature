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
