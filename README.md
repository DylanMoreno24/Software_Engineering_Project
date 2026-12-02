# Software Engineering Project

## Run

Use Java 17. From `software_engineering_project`, run:

```powershell
mvn exec:java
```

This starts `com.rent_a_car_system.Main` and opens the Swing login window.
The app uses `RentACarDB.accdb` in the Maven project folder by default. To use
another database, set the `rentacar.db` Java system property or `RENTACAR_DB`
environment variable. Missing `Employee` and `TimeLog` tables are initialized
at startup; the database must already contain employee accounts to sign in.

## Test

From `software_engineering_project`, run `mvn test`.