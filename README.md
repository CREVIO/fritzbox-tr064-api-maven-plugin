# FritzTR064

Java-library to communicate with the AVM FritzBox by using the TR-064 protocol.

## Dependencies

This library requires Java 25 and depends on:

* [HttpClient 5.x](https://hc.apache.org/httpcomponents-client-5.6.x/)

## Authentication

When a username and password are given, the library authenticates with HTTP digest authentication, as used by the Fritz!Box for TR-064:

* Credentials are only sent after the box asks for them, and only to the configured address (scheme, host and port). Use the same address the box answers on.
* Basic authentication challenges are not answered, so the password is never sent in cleartext.

## Quickstart

Get all the posibel Actions:

```java
FritzConnection fc = new FritzConnection("192.168.1.1","<username>","<password>");
fc.init();
fc.printInfo();
```
The next Example shows how you can get the number of connected Wlan Devices:
```java
FritzConnection fc = new FritzConnection("192.168.1.1","<username>","<password>");
fc.init();
Service service = fc.getService("WLANConfiguration:1");
Action action = service.getAction("GetTotalAssociations");
Response response = action.execute();
int deviceCount = response.getValueAsInteger("NewTotalAssociations");

```
For more examples see: [The Example Folder](https://github.com/mirthas/FritzTR064/tree/master/examples)

## Resorces
* [AVM API Description](http://avm.de/service/schnittstellen/) (German)
* [Examples](https://github.com/mirthas/FritzTR064/tree/master/examples)
