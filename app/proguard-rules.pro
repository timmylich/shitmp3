# yt-dlp / ffmpeg wrapper: reflection + Jackson JSON models.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
# yt-dlp unpacks its Python bundle with commons-compress, which finds zip extra-field classes by reflection.
-keep class org.apache.commons.compress.** { *; }
