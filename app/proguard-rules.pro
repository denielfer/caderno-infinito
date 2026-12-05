# Regras do R8 para a build release (as bibliotecas trazem as delas).
# O app não usa reflexão; os nomes nos rastros de erro ajudam a diagnosticar no tablet.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
