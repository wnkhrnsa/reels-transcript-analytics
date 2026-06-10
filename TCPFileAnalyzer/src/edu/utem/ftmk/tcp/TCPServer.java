package edu.utem.ftmk.tcp;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * TCPServer
 *
 * Server-side program for transcript file analysis.
 * Receives transcript file paths from client,
 * analyzes the file, and sends the analysis
 * result back to the client.
 */
public class TCPServer {

    // Port number used for server connection
    public static final int PORT = 5000;

    public static void main(String[] args) {

        // Create logger for server activity
        Logger logger =
                new Logger("server-log.txt");

        logger.log(
                "=== TCP FILE ANALYZER SERVER ==="
        );

        // Start server socket
        try (ServerSocket serverSocket =
                     new ServerSocket(PORT)) {

            logger.log(
                    "Server started on port "
                    + PORT
            );

            // Server waits for client requests
            while (true) {

                logger.log(
                        "Waiting for client..."
                );

                // Accept client connection
                Socket socket =
                        serverSocket.accept();

                logger.log(
                        "Client connected: "
                        + socket.getInetAddress()
                );

                // Input stream from client
                ObjectInputStream input =
                        new ObjectInputStream(
                                socket.getInputStream()
                        );

                // Output stream to client
                ObjectOutputStream output =
                        new ObjectOutputStream(
                                socket.getOutputStream()
                        );

                // Receive transcript file path
                String filePath =
                        (String) input.readObject();

                logger.log(
                        "Received file path: "
                        + filePath
                );

                // Analyze transcript file
                FileAnalyzer analyzer =
                        new FileAnalyzer();

                AnalysisResult result =
                        analyzer.analyze(filePath);
                
                logger.log(
                        ">> File analysis completed successfully."
                );

                // Send analysis result back to client
                output.writeObject(result);

                logger.log(
                        ">> Analysis result successfully sent to client."
                );

                // Close client connection
                socket.close();

                logger.log(
                        "Client connection closed."
                );
            }

        } catch (Exception e) {

            logger.log(
                    "Server error: "
                    + e.getMessage()
            );

            e.printStackTrace();
        }
    }
}