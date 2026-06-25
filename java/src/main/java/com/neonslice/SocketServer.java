package com.neonslice;

import org.json.JSONObject;

import java.io.DataInputStream;
import java.net.ServerSocket;
import java.net.Socket;
import javafx.scene.image.Image;
import java.io.ByteArrayInputStream;

public class SocketServer implements Runnable {

    private int port;
    private volatile boolean running = true;
    private double currentX = 0;
    private double currentY = 0;
    private boolean isSlashing = false;
    private String currentGesture = "IDLE";
    
    private Image currentImage = null;

    public SocketServer(int port) {
        this.port = port;
    }

    @Override
    public void run() {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("TCP Socket Server listening on port " + port);

            while (running) {
                try (Socket clientSocket = serverSocket.accept();
                     DataInputStream dis = new DataInputStream(clientSocket.getInputStream())) {
                    System.out.println("Python Engine Connected!");
                    
                    while (running) {
                        try {
                            int jsonLen = dis.readInt();
                            byte[] jsonBytes = intReadExact(dis, jsonLen);
                            String message = new String(jsonBytes, "UTF-8");

                            int imgLen = dis.readInt();
                            byte[] imgBytes = intReadExact(dis, imgLen);

                            // Parse JSON
                            JSONObject json = new JSONObject(message);
                            currentX = json.getDouble("x");
                            currentY = json.getDouble("y");
                            isSlashing = json.getBoolean("is_slashing");
                            currentGesture = json.getString("gesture");
                            
                            // Parse Image
                            Image img = new Image(new ByteArrayInputStream(imgBytes));
                            currentImage = img;
                        } catch (Exception e) {
                            System.err.println("Client disconnected or error: " + e.getMessage());
                            break;
                        }
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private byte[] intReadExact(DataInputStream dis, int len) throws Exception {
        byte[] buffer = new byte[len];
        int read = 0;
        while (read < len) {
            int count = dis.read(buffer, read, len - read);
            if (count < 0) throw new java.io.EOFException();
            read += count;
        }
        return buffer;
    }

    public void stop() {
        running = false;
    }

    public double getCurrentX() {
        return currentX;
    }

    public double getCurrentY() {
        return currentY;
    }

    public boolean isSlashing() {
        return isSlashing;
    }

    public String getCurrentGesture() {
        return currentGesture;
    }
    
    public Image getCurrentImage() {
        return currentImage;
    }
}
