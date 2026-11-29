# Project-specific R8 rules are added with the features that require them.
# JNI resolves these class and method names at runtime.
-keep class com.onyxmind.app.data.inference.NativeModelException {
    <init>(int, java.lang.String);
}
-keep class com.onyxmind.app.domain.inference.NativeGenerationStep {
    <init>(int, byte[]);
}
-keep class com.onyxmind.app.data.inference.LlamaJniBridge {
    native <methods>;
}
