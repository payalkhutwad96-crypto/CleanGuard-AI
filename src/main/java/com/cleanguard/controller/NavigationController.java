package com.cleanguard.controller;

// NOTE: This controller intentionally has no route mappings.
//
// Every route that was previously defined here already has its own
// dedicated, working controller elsewhere in this project:
//   /monitoring     -> MonitoringController.java
//   /analytics      -> AnalyticsController.java
//   /reports        -> ReportController.java
//   /users          -> UserController.java
//   /notifications  -> NotificationController.java
//   /profile        -> ProfileController.java
//   /settings       -> SettingsController.java
//   /incidents      -> IncidentController.java
//
// Keeping any @GetMapping here duplicates those existing controllers and
// causes Spring Boot to fail at startup with:
//   "Ambiguous mapping. Cannot map '...' method ... There is already
//    '...' bean method ... mapped."
//
// This class has no @Controller / @RestController annotation, so Spring
// does not register it as a bean and it does not participate in request
// mapping at all. It is left in the project only so the file exists;
// it has zero effect on the running application.

public class NavigationController {
}