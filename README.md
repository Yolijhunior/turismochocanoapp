# Turismo Chocano App

![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Material Design 3](https://img.shields.io/badge/Material%203-757575?style=for-the-badge&logo=materialdesign&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-003B57?style=for-the-badge&logo=sqlite&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)
![GitHub](https://img.shields.io/badge/GitHub-181717?style=for-the-badge&logo=github&logoColor=white)

Aplicacion movil nativa para Android desarrollada en Kotlin bajo arquitectura MVVM para la gestion operativa de viajes, venta de pasajes, registro y seguimiento de encomiendas, consulta de documentos, manifiestos, reportes y cierre de caja.

## Arquitectura y tecnologias

- **Lenguaje y plataforma:** Kotlin sobre Android SDK.
- **Arquitectura:** MVVM (`ViewModel`, estados de UI y repositorios).
- **Persistencia local:** SQLite (`ChocanoDbHelper`, reglas de negocio y modelos locales).
- **Servicios en la nube:** Firebase (`google-services.json` / Firestore).
- **Interfaz:** XML Layouts y Material 3.

## Modulos principales

- **Acceso e inicio:** `SplashActivity`, `LoginActivity` y `RegisterActivity`.
- **Operaciones y gestion:** `HomeActivity`, `PasajesHoyActivity`, `ManifiestoActivity`, `ReportesActivity`, `CierreCajaActivity`, `SalaryActivity`, `UbicacionActivity`, `ProfileActivity` y `AboutActivity`.
- **Reservas y viajes:** `SearchTripActivity`, `TripResultsActivity` y `SeatSelectionActivity`.
- **Encomiendas:** `EncomiendaRegisterActivity` y `EncomiendaTrackingActivity`.

## Ejecucion local

1. Clona el repositorio desde `https://github.com/Yolijhunior/turismochocanoapp.git`.
2. Abre el proyecto en Android Studio y espera la sincronizacion de Gradle.
3. Verifica que exista `app/google-services.json` y `local.properties` configurado con tu SDK de Android.
4. Ejecuta la aplicacion en un emulador o dispositivo fisico.
