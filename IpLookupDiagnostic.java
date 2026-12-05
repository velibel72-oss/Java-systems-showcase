import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

public class IpLookupDiagnostic {

    public static class SearchResult {
        public final int index;
        public final int comparisons;
        public final long elapsedNanos;

        public SearchResult(int index, int comparisons, long elapsedNanos) {
            this.index = index;
            this.comparisons = comparisons;
            this.elapsedNanos = elapsedNanos;
        }
    }

    public static boolean isValidIpv4(String ip) {
        if (ip == null) {
            return false;
        }
        String[] parts = ip.trim().split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || (part.length() > 1 && part.startsWith("0"))) {
                return false;
            }
            try {
                int octet = Integer.parseInt(part);
                if (octet < 0 || octet > 255) {
                    return false;
                }
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    public static long ipv4ToLong(String ip) {
        String[] parts = ip.trim().split("\\.");
        long result = 0;
        for (String part : parts) {
            result = (result << 8) | Integer.parseInt(part);
        }
        return result;
    }

    public static SearchResult linearSearch(long[] ips, long target) {
        long start = System.nanoTime();
        int comparisons = 0;

        for (int i = 0; i < ips.length; i++) {
            comparisons++;
            if (ips[i] == target) {
                return new SearchResult(i, comparisons, System.nanoTime() - start);
            }
        }
        return new SearchResult(-1, comparisons, System.nanoTime() - start);
    }

    public static SearchResult binarySearch(long[] sortedIps, long target) {
        long start = System.nanoTime();
        int comparisons = 0;
        int low = 0;
        int high = sortedIps.length - 1;

        while (low <= high) {
            int mid = low + (high - low) / 2;
            comparisons++;

            if (sortedIps[mid] < target) {
                low = mid + 1;
            } else if (sortedIps[mid] > target) {
                high = mid - 1;
            } else {
                return new SearchResult(mid, comparisons, System.nanoTime() - start);
            }
        }
        return new SearchResult(-1, comparisons, System.nanoTime() - start);
    }

    private static long[] loadIpsFromFile(String filename) {
        List<Long> parsed = new ArrayList<>();
        File file = new File(filename);

        try (Scanner fileScanner = new Scanner(file)) {
            while (fileScanner.hasNext()) {
                String token = fileScanner.next().trim();
                if (isValidIpv4(token)) {
                    parsed.add(ipv4ToLong(token));
                } else {
                    System.err.println("Skipped invalid IPv4 entry: '" + token + "'");
                }
            }
        } catch (FileNotFoundException e) {
            System.err.println("Input file not found ('" + filename + "'). Using fallback default IPs.");
            return new long[]{
                ipv4ToLong("10.0.0.1"),
                ipv4ToLong("192.168.1.1"),
                ipv4ToLong("8.8.8.8")
            };
        }

        if (parsed.isEmpty()) {
            System.err.println("No valid IPv4 addresses in file. Using fallback default IPs.");
            return new long[]{
                ipv4ToLong("10.0.0.1"),
                ipv4ToLong("192.168.1.1"),
                ipv4ToLong("8.8.8.8")
            };
        }

        return parsed.stream().mapToLong(Long::longValue).toArray();
    }

    private static void printReport(String label, String targetIp, SearchResult res) {
        String status = (res.index != -1) ? "FOUND at index " + res.index : "NOT FOUND";
        System.out.printf("%-16s | IP %-15s | %-20s | Comps: %-4d | Time: %6d ns%n",
                label, targetIp, status, res.comparisons, res.elapsedNanos);
    }

    public static void main(String[] args) {
        String inputFile = (args.length > 0) ? args[0] : "monitored_ips.txt";
        long[] ips = loadIpsFromFile(inputFile);

        long[] sortedIps = Arrays.copyOf(ips, ips.length);
        Arrays.sort(sortedIps);

        System.out.println("Loaded " + ips.length + " valid IPv4 address(es).");

        Scanner inputScanner = new Scanner(System.in);
        String targetIp;

        while (true) {
            System.out.print("Enter an IPv4 address to audit: ");
            targetIp = inputScanner.next().trim();
            if (isValidIpv4(targetIp)) {
                break;
            }
            System.out.println("Invalid IPv4 format. Example: 192.168.1.10");
        }

        long targetValue = ipv4ToLong(targetIp);
        System.out.println("\n--- IP Audit Lookup Summary ---");
        printReport("Linear (Raw)", targetIp, linearSearch(ips, targetValue));
        printReport("Binary (Sorted)", targetIp, binarySearch(sortedIps, targetValue));

        inputScanner.close();
    }
}