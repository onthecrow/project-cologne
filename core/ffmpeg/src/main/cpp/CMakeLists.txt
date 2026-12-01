cmake_minimum_required(VERSION 3.22.1)
project(cologne_ffmpeg C)

# FFMPEG_ROOT is ffmpeg/out, filled by ffmpeg/build.sh.
set(FFMPEG_DIR ${FFMPEG_ROOT}/${ANDROID_ABI})

add_library(cologne_ffmpeg SHARED cologne_ffmpeg.c)
target_compile_options(cologne_ffmpeg PRIVATE -Wall -Wno-unused-parameter)
target_include_directories(cologne_ffmpeg PRIVATE ${FFMPEG_DIR}/include)

# Shared, so the LGPL libraries stay replaceable; Gradle packages imported libraries with the module.
set(FFMPEG_LIBRARIES avformat avcodec swresample swscale avutil)
foreach(library ${FFMPEG_LIBRARIES})
    add_library(${library} SHARED IMPORTED)
    set_target_properties(${library} PROPERTIES IMPORTED_LOCATION ${FFMPEG_DIR}/lib/lib${library}.so)
endforeach()

# nativewindow: ANativeWindow_setBuffersTransform (API 26).
# jnigraphics: the frame grabber writes into Bitmaps.
target_link_libraries(cologne_ffmpeg ${FFMPEG_LIBRARIES} android nativewindow jnigraphics log)
# Google Play asks for 16 KB pages on target API 35+.
target_link_options(cologne_ffmpeg PRIVATE -Wl,-z,max-page-size=16384)
