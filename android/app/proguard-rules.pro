# Gson lit les classes de données par réflexion : on garde leurs champs.
-keep class sn.tontine.solidaire.data.** { *; }
-keepattributes Signature, *Annotation*
# Retrofit
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
