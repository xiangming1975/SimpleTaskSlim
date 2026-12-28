# R8 configuration for release builds.
#
# The previous configuration disabled shrinking and optimization and kept every
# class, which made the APK unnecessarily large. Modern AndroidX/Material/Room
# libraries ship their own consumer rules, so only app-specific reflection
# surfaces need to be kept here.

# LuaJ executes user Lua scripts at runtime. Keep the runtime, standard
# libraries and the Lua-to-bytecode compiler used by LuaSandbox. The unused
# subpackages (luajc, parser, ast, script, server) are shrunk away.
-keep class org.luaj.vm2.* { *; }
-keep class org.luaj.vm2.lib.** { *; }
-keep class org.luaj.vm2.compiler.** { *; }
-dontwarn org.luaj.**
-dontwarn javax.script.**

# Keep line numbers for readable crash stack traces in release builds.
-keepattributes SourceFile,LineNumberTable
