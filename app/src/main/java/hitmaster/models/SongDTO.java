package hitmaster.models;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class SongDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    public int id;
    public int year;
    public List<String> artists;
    public List<String> titles;
    public String spotifyUri;
    public int colorIdx;
    public String purpose;

    public List<SongDTO> songList;
    public List<Integer> colorIdxs;

    public SongDTO(Song song, String purpose) {
        this.id = song.id;
        this.year = song.year;
        this.spotifyUri = song.spotify;

        if (song.artists != null) {
            this.artists = new ArrayList<>(song.artists);
        }
        else {
            this.artists = new ArrayList<>();
        }

        if (song.titles != null) {
            this.titles = new ArrayList<>(song.titles);
        }
        else {
            this.titles = new ArrayList<>();
        }

        this.purpose = purpose;
    }

    public SongDTO(Song song, int colorIdx, String purpose) {
        this.id = song.id;
        this.year = song.year;
        this.spotifyUri = song.spotify;
        this.colorIdx = colorIdx;

        if (song.artists != null) {
            this.artists = new ArrayList<>(song.artists);
        }
        else {
            this.artists = new ArrayList<>();
        }

        if (song.titles != null) {
            this.titles = new ArrayList<>(song.titles);
        }
        else {
            this.titles = new ArrayList<>();
        }

        this.purpose = purpose;
    }

    public SongDTO(List<Song> songs, String purpose) {
        this.purpose = purpose;
        this.songList = new ArrayList<>();
        for (Song s : songs) {
            this.songList.add(new SongDTO(s, purpose));
        }
    }

    public SongDTO(List<Song> songs, List<Integer> colorIdxs, String purpose) {
        this.purpose = purpose;
        this.songList = new ArrayList<>();
        this.colorIdxs = colorIdxs;

        for (Song s : songs) {
            this.songList.add(new SongDTO(s, purpose));
        }
    }

    public Song toSong() {
        Song s = new Song();
        s.id = this.id;
        s.year = this.year;
        s.artists = this.artists;
        s.titles = this.titles;
        s.spotify = this.spotifyUri;
        return s;
    }
}