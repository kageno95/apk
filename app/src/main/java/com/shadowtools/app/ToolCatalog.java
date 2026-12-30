package com.shadowtools.app;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Complete tool catalog ported from tools.js — preserves all 16 platforms,
 * Auto-Detect, History, and AM Premium without removing any feature.
 */
public final class ToolCatalog {
    public static final class Tool {
        public final String id;
        public final String group;
        public final String name;
        public final String shortName;
        public final String category;
        public final String icon;
        public final String titlePrefix;
        public final String titleAccent;
        public final String description;
        public final String placeholder;
        public final String example;
        public final String badge;
        public final boolean isSpecialView; // "history" or "amprem" or "home"
        public final boolean isTeal;

        Tool(String id, String group, String name, String shortName, String category,
             String icon, String titlePrefix, String titleAccent, String description,
             String placeholder, String example, String badge, boolean isSpecialView, boolean isTeal) {
            this.id = id;
            this.group = group;
            this.name = name;
            this.shortName = shortName;
            this.category = category;
            this.icon = icon;
            this.titlePrefix = titlePrefix;
            this.titleAccent = titleAccent;
            this.description = description;
            this.placeholder = placeholder;
            this.example = example;
            this.badge = badge;
            this.isSpecialView = isSpecialView;
            this.isTeal = isTeal;
        }
    }

    public static final List<Tool> TOOLS = Arrays.asList(
            new Tool("home", "Utama", "Beranda", "Beranda", "MEDIA TOOLKIT", "home",
                    "Shadow", "Tools", "Pilih media yang ingin kamu kelola.",
                    "Tempel link YouTube, TikTok, Instagram, Spotify, MediaFire...",
                    "https://www.youtube.com/watch?v=dQw4w9WgXcQ", null, true, false),

            new Tool("auto", "Utama", "Auto-Detect", "Auto", "OTOMATIS", "sparkles",
                    "All-in-One ", "Downloader",
                    "Tempel tautan dari 16 platform media atau kata kunci. YouTube mendukung video tunggal maupun playlist.",
                    "Tempel link YouTube, TikTok, Instagram, Spotify, MediaFire...",
                    "https://www.youtube.com/watch?v=dQw4w9WgXcQ", null, false, false),

            new Tool("history", "Utama", "Riwayat", "Riwayat", "LOKAL", "clock",
                    "Riwayat ", "Unduhan",
                    "Daftar tautan yang pernah kamu proses disimpan lokal di perangkat ini.",
                    "", "", null, true, false),

            new Tool("youtube", "Video & Sosmed", "YouTube / YT Music", "YouTube", "VIDEO & PLAYLIST", "play",
                    "YouTube & ", "YT Music",
                    "Mendukung video tunggal (non-playlist), Shorts, youtu.be, maupun Playlist penuh. Link YouTube Music otomatis ke MP3.",
                    "https://www.youtube.com/watch?v=... atau link playlist...",
                    "https://www.youtube.com/watch?v=dQw4w9WgXcQ", null, false, false),

            new Tool("tiktok", "Video & Sosmed", "TikTok", "TikTok", "VIDEO, SLIDE & AUDIO", "video",
                    "TikTok ", "Downloader",
                    "Unduh video tanpa watermark (HD), slideshow foto, audio MP3, atau ketik kata kunci untuk mencari video TikTok.",
                    "Link vt.tiktok.com/... atau ketik kata kunci pencarian",
                    "kaneki edit", null, false, false),

            new Tool("instagram", "Video & Sosmed", "Instagram", "Instagram", "REELS, POST & STORY", "camera",
                    "Instagram ", "Downloader",
                    "Unduh foto, video, carousel, dan Reels publik melalui tautan langsung Instagram.",
                    "https://www.instagram.com/reel/...",
                    "https://www.instagram.com/reel/C8x1234/", null, false, false),

            new Tool("twitter", "Video & Sosmed", "X / Twitter", "X / Twitter", "VIDEO & GAMBAR", "hash",
                    "X / ", "Twitter",
                    "Ambil video MP4 dengan berbagai pilihan kualitas serta gambar dari postingan X/Twitter publik.",
                    "https://x.com/username/status/...",
                    "https://x.com/i/status/1234567890", null, false, false),

            new Tool("threads", "Video & Sosmed", "Threads", "Threads", "FOTO & VIDEO", "share",
                    "Threads ", "Downloader",
                    "Unduh foto maupun video resolusi asli dari postingan Threads.",
                    "https://www.threads.net/@username/post/...",
                    "https://www.threads.net/@zuck/post/xxx", null, false, false),

            new Tool("douyin", "Video & Sosmed", "Douyin", "Douyin", "TIKTOK CHINA", "video",
                    "Douyin ", "Downloader",
                    "Unduh video dan audio dari tautan Douyin (v.douyin.com / douyin.com).",
                    "https://v.douyin.com/...",
                    "https://v.douyin.com/xxx", null, false, false),

            new Tool("pinterest", "Video & Sosmed", "Pinterest", "Pinterest", "GAMBAR & VIDEO", "image",
                    "Pinterest ", "Downloader",
                    "Simpan pin gambar dan video dari pinterest.com atau tautan pendek pin.it.",
                    "https://pin.it/... atau https://pinterest.com/pin/...",
                    "https://pin.it/xxx", null, false, false),

            new Tool("xiaohongshu", "Video & Sosmed", "RedNote (XHS)", "RedNote", "XIAOHONGSHU", "image",
                    "RedNote / ", "XHS",
                    "Ekstrak video maupun album foto dari tautan xiaohongshu.com atau xhslink.com.",
                    "https://xhslink.com/... atau xiaohongshu.com/...",
                    "https://xhslink.com/xxx", null, false, false),

            new Tool("capcut", "Video & Sosmed", "CapCut", "CapCut", "VIDEO TEMPLATE", "film",
                    "CapCut ", "Downloader",
                    "Unduh video original dari tautan template maupun postingan CapCut.",
                    "https://www.capcut.com/t/...",
                    "https://www.capcut.com/t/xxx", null, false, false),

            new Tool("snackvideo", "Video & Sosmed", "SnackVideo", "SnackVideo", "VIDEO PENDEK", "film",
                    "Snack", "Video",
                    "Simpan video dari tautan snackvideo.com tanpa repot.",
                    "https://www.snackvideo.com/@xxx/video/xxx",
                    "https://www.snackvideo.com/@xxx/video/xxx", null, false, false),

            new Tool("cocofun", "Video & Sosmed", "CocoFun", "CocoFun", "VIDEO PENDEK", "film",
                    "Coco", "Fun",
                    "Unduh video CocoFun versi tanpa watermark maupun dengan watermark.",
                    "https://www.cocofun.com/share/post/...",
                    "https://www.cocofun.com/share/post/xxx", null, false, false),

            new Tool("likee", "Video & Sosmed", "Likee", "Likee", "VIDEO PENDEK", "film",
                    "Likee ", "Downloader",
                    "Ekstrak video dari likee.video atau likee.com (via fallback AIO).",
                    "https://likee.video/@xxx/video/...",
                    "https://likee.video/@xxx", null, false, false),

            new Tool("spotify", "Musik", "Spotify", "Spotify", "AUDIO & CARI LAGU", "music",
                    "Spotify ", "MP3",
                    "Cari judul lagu atau tempel tautan track Spotify.",
                    "Judul lagu (cth: shape of you) atau link open.spotify.com/track/...",
                    "shape of you", null, false, false),

            new Tool("soundcloud", "Musik", "SoundCloud", "SoundCloud", "TRACK & PLAYLIST", "radio",
                    "Sound", "Cloud",
                    "Unduh lagu tunggal maupun telusuri daftar lagu playlist dari soundcloud.com & on.soundcloud.com.",
                    "https://soundcloud.com/artist/track atau link playlist",
                    "https://soundcloud.com/artist/track", null, false, false),

            new Tool("mediafire", "File & Cloud", "MediaFire", "MediaFire", "FILE HOSTING", "folder",
                    "Media", "Fire",
                    "Ambil metadata lengkap (ukuran, tipe, tanggal upload) dan tautan unduhan langsung MediaFire.",
                    "https://www.mediafire.com/file/...",
                    "https://www.mediafire.com/file/xxx", null, false, false),

            new Tool("terabox", "File & Cloud", "TeraBox", "TeraBox", "CLOUD STORAGE", "folder",
                    "Tera", "Box",
                    "Resolver tautan file TeraBox. Memakai fallback API publik jika tersedia.",
                    "https://terabox.com/s/...",
                    "https://terabox.com/s/xxx", null, false, false),

            new Tool("amprem", "Fitur Khusus", "AM Premium", "AM Premium", "FITUR KHUSUS", "crown",
                    "Alight Motion ", "Premium",
                    "Kirim magic link verifikasi ke email kamu, lalu tempel tautan sign-in dari Alight Creative untuk mengaktifkan status premium.",
                    "", "", "TOOL", true, true)
    );

    public static Tool get(String id) {
        if (id == null) return TOOLS.get(0);
        for (Tool t : TOOLS) {
            if (t.id.equals(id)) return t;
        }
        return TOOLS.get(0);
    }

    public static String detectPlatformClient(String input) {
        String s = input == null ? "" : input.trim().toLowerCase(Locale.US);
        if (s.isEmpty()) return null;
        if (s.contains("music.youtube.com")) return "youtube";
        if (s.contains("youtube.com") || s.contains("youtu.be")) return "youtube";
        if (s.contains("tiktok.com")) return "tiktok";
        if (s.contains("instagram.com")) return "instagram";
        if (Pattern.compile("(?:^|//|\\.)(?:x|twitter)\\.com(?:/|$)").matcher(s).find()) return "twitter";
        if (s.contains("threads.net") || s.contains("threads.com")) return "threads";
        if (s.contains("douyin.com")) return "douyin";
        if (s.contains("pinterest.") || s.contains("pin.it")) return "pinterest";
        if (s.contains("xiaohongshu.com") || s.contains("xhslink.com")) return "xiaohongshu";
        if (s.contains("soundcloud.com") || s.contains("snd.sc")) return "soundcloud";
        if (s.contains("open.spotify.com")) return "spotify";
        if (s.contains("mediafire.com")) return "mediafire";
        if (Pattern.compile("terabox|1024terabox|teraboxapp|teraboxlink|freeterabox|nephobox|4funbox").matcher(s).find()) {
            return "terabox";
        }
        if (s.contains("capcut.com")) return "capcut";
        if (s.contains("cocofun.com")) return "cocofun";
        if (s.contains("snackvideo.com")) return "snackvideo";
        if (Pattern.compile("likee\\.(?:video|com)").matcher(s).find()) return "likee";
        return null;
    }

    private ToolCatalog() {}
}
