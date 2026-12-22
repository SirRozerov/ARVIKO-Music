# La clave de Telegram vive en código nativo, como en ARVIKO Shop. Solo se compila con -Parviko.claveOficial=true.
# clave.h lo genera Gradle en build/ (nunca en el proyecto).
cmake_minimum_required(VERSION 3.22.1)
project(arvk C)
add_library(arvk SHARED arvk.c)
target_include_directories(arvk PRIVATE ${ARVIKO_GEN})
target_compile_options(arvk PRIVATE -O2 -fvisibility=hidden -fno-unwind-tables -fno-asynchronous-unwind-tables)
target_link_options(arvk PRIVATE -s -Wl,--gc-sections -Wl,--exclude-libs,ALL)
