package me.kall.narutoloading.media;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaNamingTest {
    @Test
    void stripsKnownMediaExtensions() {
        assertEquals("clip", MediaNaming.mediaName("clip.mp4"));
        assertEquals("clip", MediaNaming.mediaName("clip.audio.mp3"));
        assertEquals("clip", MediaNaming.mediaName("clip.MKV"));
    }

    @Test
    void pairsAudioWithTheSameVideoName() {
        assertTrue(MediaNaming.wouldOverwrite("clip", "clip.mp4"));
        assertTrue(MediaNaming.wouldOverwrite("clip", "clip.audio.ogg"));
        assertFalse(MediaNaming.wouldOverwrite("clip", "other.mp4"));
    }

    @Test
    void recognizesSupportedMediaFiles() {
        assertTrue(MediaNaming.isMediaFile("clip.webm"));
        assertTrue(MediaNaming.isMediaFile("clip.flac"));
        assertFalse(MediaNaming.isMediaFile("clip.txt"));
    }

    @Test
    void rejectsUnusableDownloadNames() {
        assertTrue(MediaNaming.isValidDownloadName("Naruto CG 10th"));
        assertTrue(MediaNaming.isValidDownloadName("  火影忍者  "));

        assertFalse(MediaNaming.isValidDownloadName(""));
        assertFalse(MediaNaming.isValidDownloadName("   "));
        assertFalse(MediaNaming.isValidDownloadName("."));
        assertFalse(MediaNaming.isValidDownloadName(".."));
        assertFalse(MediaNaming.isValidDownloadName("a/b"));
        assertFalse(MediaNaming.isValidDownloadName("a\\b"));
        assertFalse(MediaNaming.isValidDownloadName("a:b"));
        assertFalse(MediaNaming.isValidDownloadName("a?b"));
        assertFalse(MediaNaming.isValidDownloadName("a\u0007b"));
    }

    @Test
    void acceptsEmptyOrHttpLinks() {
        assertTrue(MediaNaming.looksLikeUrl(""));
        assertTrue(MediaNaming.looksLikeUrl("  "));
        assertTrue(MediaNaming.looksLikeUrl("https://example.com/v"));
        assertTrue(MediaNaming.looksLikeUrl(" http://example.com/v "));

        assertFalse(MediaNaming.looksLikeUrl("ftp://example.com/v"));
        assertFalse(MediaNaming.looksLikeUrl("example.com/v"));
    }
}
