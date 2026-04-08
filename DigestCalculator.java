
import java.io.File;
import java.nio.file.Files;
import java.security.*;
import java.util.ArrayList;
import java.util.List;

class DigestCalculator {
    public static void main(String[] args) throws NoSuchAlgorithmException {
        /* Arguments parsing */
        // if (args.length < 3) {
        //     System.err.println("Args must be: digest type, path to files and path to digest list");
        //     System.exit(1);
        // }

        String digestType = args[0];
        String pathToFiles = args[1];
        String pathToDigestList = args[2];

        /* Checking if arguments are valid */
        List<String> knownDigests = new ArrayList<>(List.of("MD5", "SHA1", "SHA256", "SHA512"));
        if (!knownDigests.contains(digestType)) {
            System.err.println("Digest must be one of the following: MD5, SHA1, SHA256, SHA512");
            System.exit(1);
        }
        File filesFolder = new File(pathToFiles);
        if (!filesFolder.exists()) {
            System.err.println("Error: The path '" + pathToFiles + "' does not exist or is not a directory.");
            System.exit(1);
        }
        File digestList = new File(pathToDigestList);
        if (!digestList.exists()) {
            System.err.println("Error: The path '" + pathToFiles + "' does not exist or is not a directory.");
            System.exit(1);
        }
        
        MessageDigest messageDigest = MessageDigest.getInstance(digestType);

        /* Main loop */
        for (File file : filesFolder.listFiles()) {
            try {
                byte[] fileContentBytes = Files.readAllBytes(file.toPath());
                messageDigest.update(fileContentBytes);
                byte [] digest = messageDigest.digest();
                System.out.println( "\nDigest length: " + digest.length * 8 + "bits" );

            } catch (Exception e) {
                System.err.println("Error reading file " + file.getName());
                continue;
            }

        }
    }
}