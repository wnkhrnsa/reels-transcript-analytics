package edu.utem.ftmk.tcp;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Scanner;

/**
 * TCPClient
 *
 * Client-side program for transcript file analysis.
 * Sends transcript file paths to the server
 * and receives file analysis results.
 */
public class TCPClient {

    // Server host address
    public static final String HOST = "localhost";

    // Port number used for connection
    public static final int PORT = 5000;

    public static void main(String[] args) {

        // Create logger for client activity
        Logger logger =
                new Logger("client-log.txt");

        logger.log("=== TCP FILE ANALYZER CLIENT ===");

        // Scanner for user input
        Scanner scanner = new Scanner(System.in);

        try {

            // Connect to server
            Socket socket =
                    new Socket(HOST, PORT);

            logger.log("Connected to server.");

            // Output stream to server
            ObjectOutputStream output =
                    new ObjectOutputStream(
                            socket.getOutputStream()
                    );

            // Input stream from server
            ObjectInputStream input =
                    new ObjectInputStream(
                            socket.getInputStream()
                    );

            // Ask user for transcript file path
            System.out.print(
                    "Enter transcript file path: "
            );

            String filePath =
                    scanner.nextLine();

            // Send file path to server
            output.writeObject(filePath);

            logger.log(
                    ">> File path sent to server."
            );

            // Receive analysis result from server
            AnalysisResult result =
                    (AnalysisResult) input.readObject();

            logger.log(
                    ">> Analysis received from server."
            );

            // Display analysis result
            logger.log(result.toString());

            // Close socket connection
            socket.close();

            logger.log(
                    "Connection closed."
            );

        } catch (Exception e) {

            logger.log(
                    "Client error: "
                            + e.getMessage()
            );

            e.printStackTrace();
        }

        // Pause console before exiting
        System.out.println("\nPress ENTER to exit...");
        scanner.nextLine();

        scanner.close();
    }
}