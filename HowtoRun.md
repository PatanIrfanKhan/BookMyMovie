1. Open kafka folder from c drive in this path C:\kafka_2.13-3.9.1\bin\windows
2. Remove kafka-logs folder C:\kafka_2.13-3.9.1\bin\windows otherwise kafka-server will crash
3. Open cmd from this path C:\kafka_2.13-3.9.1\bin\windows
4. Start zookeeper with this command zookeeper-server-start.bat ..\..\config\zookeeper.properties
5. Start Kafka Server with this command kafka-server-start.bat ..\..\config\server.properties
6. After successful start of both zookeeper and kafka server start the application by using run button- to run backend code.
7. Open Bookmymovie-frontend folder and click on index file. Then frontend will open. 
8. You can use the frontend application and you have run the application successfully.