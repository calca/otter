# Regole R8 di Calm Otter. Le librerie (Room, Glance, CameraX, Tink di
# security-crypto, Compose) portano le proprie consumer rules; qui solo
# quello che l'app istanzia o legge per nome.

# Glance istanzia le ActionCallback per nome di classe (actionRunCallback<T>()).
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }

# Gli enum salvati per nome (valueOf, entries + name) non servono regole:
# R8 conserva i nomi degli enum e non li "spacchetta" se name() o valueOf()
# sono usati. La vecchia regola li teneva tutti interi e Play segnalava
# l'ottimizzazione R8 come migliorabile (2026-12-10).

# Nomi di file e righe leggibili nei crash deoffuscati da Play.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
