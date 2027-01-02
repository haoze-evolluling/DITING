#pragma once

#if defined(_WIN32)
#if defined(DITING_BUILD_SHARED)
#define DITING_EXPORT __declspec(dllexport)
#else
#define DITING_EXPORT
#endif
#else
#define DITING_EXPORT __attribute__((visibility("default")))
#endif
