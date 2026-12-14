cmake_minimum_required(VERSION 3.22)
project(unrarjni CXX)

# RarLab 官方 unrar 7.23 源码（只用于解压）
set(UNRAR_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/unrar)
set(UNRAR_SRC
    rar strlist strfn pathfn smallfn global file filefn filcreat
    archive arcread unicode system crypt crc rawread encname
    resource match timefn rdwrfn consio options errhnd rarvm secpassword
    rijndael getbits sha1 sha256 blake2s hash extinfo extract volume
    list find unpack headers threadpool rs16 cmddata ui largepage
    filestr scantree dll qopen)
list(TRANSFORM UNRAR_SRC PREPEND ${UNRAR_DIR}/)
list(TRANSFORM UNRAR_SRC APPEND .cpp)

add_library(unrarjni SHARED unrar_jni.cpp ${UNRAR_SRC})
target_include_directories(unrarjni PRIVATE ${UNRAR_DIR})
target_compile_definitions(unrarjni PRIVATE RARDLL _FILE_OFFSET_BITS=64 _LARGEFILE_SOURCE RAR_SMP)
target_compile_options(unrarjni PRIVATE -O2 -std=c++17 -fexceptions
    -Wno-logical-op-parentheses -Wno-switch -Wno-dangling-else -Wno-unused-result)
# 安全加固：栈保护、只读重定位、不可执行栈
target_compile_options(unrarjni PRIVATE -fstack-protector-strong -D_FORTIFY_SOURCE=2)
target_link_options(unrarjni PRIVATE -Wl,-z,relro,-z,now -Wl,-z,noexecstack -Wl,--gc-sections)
target_link_libraries(unrarjni PRIVATE log)
