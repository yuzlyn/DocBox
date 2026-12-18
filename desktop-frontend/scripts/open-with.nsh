!macro docBoxTypes operation
  !insertmacro ${operation} md
  !insertmacro ${operation} markdown
  !insertmacro ${operation} txt
  !insertmacro ${operation} docx
  !insertmacro ${operation} pdf
  !insertmacro ${operation} html
  !insertmacro ${operation} htm
  !insertmacro ${operation} epub
  !insertmacro ${operation} mobi
  !insertmacro ${operation} prc
  !insertmacro ${operation} azw
  !insertmacro ${operation} azw3
  !insertmacro ${operation} fb2
!macroend

!macro docBoxAdd ext
  WriteRegStr HKCU "Software\Classes\.${ext}\OpenWithProgids" "DocBox.Desktop.Document" ""
!macroend

!macro docBoxRemove ext
  DeleteRegValue HKCU "Software\Classes\.${ext}\OpenWithProgids" "DocBox.Desktop.Document"
!macroend

!macro customInstall
  WriteRegStr HKCU "Software\Classes\DocBox.Desktop.Document" "" "DocBox"
  WriteRegStr HKCU "Software\Classes\DocBox.Desktop.Document\shell\open\command" "" '"$INSTDIR\${APP_EXECUTABLE_FILENAME}" "%1"'
  !insertmacro docBoxTypes docBoxAdd
!macroend

!macro customUnInstall
  !insertmacro docBoxTypes docBoxRemove
  DeleteRegKey HKCU "Software\Classes\DocBox.Desktop.Document"
!macroend
