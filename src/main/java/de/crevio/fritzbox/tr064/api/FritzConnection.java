/**
 * *********************************************************************************************************************
 *
 * javaAVMTR064 - open source Java TR-064 API
 *===========================================
 *
 * Copyright 2015 Marin Pollmann <pollmann.m@gmail.com>
 *
 *
 ***********************************************************************************************************************
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 *
 **********************************************************************************************************************
 */
package de.crevio.fritzbox.tr064.api;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.StandardAuthScheme;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;

import de.crevio.fritzbox.tr064.api.beans.DeviceType;
import de.crevio.fritzbox.tr064.api.beans.RootType;
import de.crevio.fritzbox.tr064.api.beans.RootType2;
import de.crevio.fritzbox.tr064.api.beans.ServiceType;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;

public class FritzConnection {

    private static int DEFAULT_PORT = 49000;
    private static String FRITZ_IGD_DESC_FILE = "igddesc.xml";
    private static String FRITZ_TR64_DESC_FILE = "tr64desc.xml";

    private Map<String, Service> services;
    private String user = null;
    private String pwd = null;
    private HttpHost targetHost;
    private HttpClientContext context;

    FritzConnection(String address, int port) {
        targetHost = new HttpHost(address, port);
        context = HttpClientContext.create();
        services = new HashMap<String, Service>();
    }

    public FritzConnection(String address) {
        this(address, DEFAULT_PORT);
    }

    public FritzConnection(String address, int port, String user, String pwd) {
        this(address, port);
        this.user = user;
        this.pwd = pwd;
    }

    public FritzConnection(String address, String user, String pwd) {
        this(address);
        this.user = user;
        this.pwd = pwd;
    }

    public void init() throws IOException, JAXBException {
        if (user != null && pwd != null) {
            BasicCredentialsProvider credsProvider = new BasicCredentialsProvider();
            credsProvider.setCredentials(new AuthScope(targetHost),
                    new UsernamePasswordCredentials(user, pwd.toCharArray()));
            context.setCredentialsProvider(credsProvider);
            context.setRequestConfig(RequestConfig.custom()
                    .setTargetPreferredAuthSchemes(List.of(StandardAuthScheme.DIGEST))
                    .build());
            readTR64();
        } else {
            readIGDDESC();
        }
    }

    private void readTR64() throws IOException, JAXBException {
        InputStream xml = getXMLIS("/" + FRITZ_TR64_DESC_FILE);
        JAXBContext jaxbContext = JAXBContext.newInstance(RootType.class);
        Unmarshaller jaxbUnmarshaller = jaxbContext.createUnmarshaller();
        RootType root = (RootType) jaxbUnmarshaller.unmarshal(xml);
        DeviceType device = root.getDevice();
        getServicesFromDevice(device);
    }

    private void readIGDDESC() throws IOException, JAXBException {
        InputStream xml = getXMLIS("/" + FRITZ_IGD_DESC_FILE);
        JAXBContext jaxbContext = JAXBContext.newInstance(RootType2.class);
        Unmarshaller jaxbUnmarshaller = jaxbContext.createUnmarshaller();
        RootType2 root = (RootType2) jaxbUnmarshaller.unmarshal(xml);
        DeviceType device = root.getDevice();
        getServicesFromDevice(device);
    }

    private void getServicesFromDevice(DeviceType device) throws IOException, JAXBException {
        for (ServiceType sT : device.getServiceList().getService()) {
            String[] tmp = sT.getServiceType().split(":");
            String key = tmp[tmp.length - 2] + ":" + tmp[tmp.length - 1];
            services.put(key, new Service(sT, this));
        }
        if (device.getDeviceList() != null) {
            for (DeviceType d : device.getDeviceList().getDevice()) {
                getServicesFromDevice(d);
            }
        }
    }

    private InputStream httpRequest(HttpHost target, ClassicHttpRequest request, HttpContext context) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            byte[] content = httpClient.execute(target, request, context, response -> {
                if (response.getCode() != HttpStatus.SC_OK) {
                    throw new IOException(response.getCode() + " " + response.getReasonPhrase());
                }
                HttpEntity entity = response.getEntity();
                byte[] body = entity != null ? EntityUtils.toByteArray(entity) : new byte[0];
                if (body.length == 0) {
                    throw new IOException("Empty response body for " + request.getMethod() + " " + request.getRequestUri());
                }
                return body;
            });
            return new ByteArrayInputStream(content);
        }
    }

    protected InputStream getXMLIS(String fileName) throws IOException {
        HttpGet httpget = new HttpGet(fileName);
        return httpRequest(targetHost, httpget, context);
    }

    protected InputStream getSOAPXMLIS(String fileName, String urn, HttpEntity entity) throws IOException {
        HttpPost httppost = new HttpPost(fileName);
        httppost.addHeader("soapaction", urn);
        httppost.addHeader("charset", "utf-8");
        httppost.addHeader("content-type", "text/xml");
        httppost.setEntity(entity);
        return httpRequest(targetHost, httppost, context);
    }

    public Map<String, Service> getServices() {
        return services;
    }

    public Service getService(String name) {
        return getServices().get(name);
    }
}
