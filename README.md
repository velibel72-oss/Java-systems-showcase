# Java Systems Showcase

A collection of lightweight Java utilities built for network diagnostics and automated data formatting in IT environments.

## Included Tools

* **`IpLookupDiagnostic.java`** — Reads target addresses from `monitored_ips.txt` to run connectivity and DNS/IP lookup checks.
* **`JsonCsvFormatting.java`** — Parses and converts structured system or log data between JSON and CSV formats for reporting.
* **`monitored_ips.txt`** — Sample configuration file listing IP addresses/hosts for diagnostic checks.

## How to Run

1. Make sure you have the Java Development Kit (JDK) installed.
2. Compile the source files in your terminal:
   ```bash
   javac IpLookupDiagnostic.java JsonCsvFormatting.java
   ```
3. Run the desired utility:
   ```bash
   java IpLookupDiagnostic
   ```
