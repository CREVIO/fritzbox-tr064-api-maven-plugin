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

import java.lang.reflect.Type;
import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import jakarta.xml.soap.SOAPException;
import jakarta.xml.soap.SOAPMessage;

public class Response {

    private SOAPMessage response;
    private Map<String, Type> stateToType;
    private Map<String, String> argumentState;
    private Map<String, String> data;

    public Response(SOAPMessage response, Map<String, Type> stateToType, Map<String, String> argumentState)
            throws SOAPException {
        this.response = response;
        this.stateToType = stateToType;
        this.argumentState = argumentState;
        this.data = new HashMap<String, String>();

        Node actionResponse = firstElement(response.getSOAPBody().getChildNodes());
        if (actionResponse == null) {
            return;
        }
        NodeList values = actionResponse.getChildNodes();
        for (int i = 0; i < values.getLength(); i++) {
            Node value = values.item(i);
            if (value.getNodeType() == Node.ELEMENT_NODE) {
                String name = value.getLocalName() != null ? value.getLocalName() : value.getNodeName();
                data.put(name, value.getTextContent());
            }
        }
    }

    private static Node firstElement(NodeList nodes) {
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i).getNodeType() == Node.ELEMENT_NODE) {
                return nodes.item(i);
            }
        }
        return null;
    }

    public SOAPMessage getSOAPMessage() {
        return response;
    }

    public Map<String, String> getData() {
        return data;
    }

    public String getValueAsString(String argument) throws NoSuchFieldException {
        if (!argumentState.containsKey(argument) || !data.containsKey(argument)) {
            throw new NoSuchFieldException(argument);
        }
        return data.get(argument);
    }

    public int getValueAsInteger(String argument) throws ClassCastException, NoSuchFieldException {
        if (!argumentState.containsKey(argument) || !data.containsKey(argument)) {
            throw new NoSuchFieldException(argument);
        }
        if (stateToType.get(argumentState.get(argument)) != Integer.class) {
            throw new ClassCastException(argument);
        }

        int ret = -1;

        try {
            ret = Integer.parseInt(data.get(argument).trim());
        } catch (NumberFormatException e) {
            throw new ClassCastException(argument + " " + e.getMessage());
        }

        return ret;
    }

    /**
     * Returns an integer value as {@code long}.
     * <p>
     * Use this for unsigned 32-bit values ({@code ui4}) such as byte counters, which can exceed
     * {@link Integer#MAX_VALUE}, and for 64-bit counters the Fritz!Box declares as {@code string}
     * (e.g. {@code NewX_AVM_DE_TotalBytesReceived64}).
     *
     * @throws ClassCastException if the argument is neither an integer nor a string type, or its value is not a number
     */
    public long getValueAsLong(String argument) throws ClassCastException, NoSuchFieldException {
        if (!argumentState.containsKey(argument) || !data.containsKey(argument)) {
            throw new NoSuchFieldException(argument);
        }
        Type type = stateToType.get(argumentState.get(argument));
        if (type != Integer.class && type != String.class) {
            throw new ClassCastException(argument);
        }
        try {
            return Long.parseLong(data.get(argument).trim());
        } catch (NumberFormatException e) {
            throw new ClassCastException(argument + " " + e.getMessage());
        }
    }

    public boolean getValueAsBoolean(String argument) throws ClassCastException, NoSuchFieldException {
        if (!argumentState.containsKey(argument) || !data.containsKey(argument)) {
            throw new NoSuchFieldException(argument);
        }
        if (stateToType.get(argumentState.get(argument)) != Boolean.class) {
            throw new ClassCastException(argument);
        }

        boolean ret = false;

        String value = data.get(argument).trim();
        if (value.equals("1") || value.equalsIgnoreCase("true")) {
            ret = true;
        } else if (value.equals("0") || value.equalsIgnoreCase("false")) {
            ret = false;
        } else {
            throw new ClassCastException(argument);
        }

        return ret;
    }

    public Date getValueAsDate(String argument) throws ClassCastException, NoSuchFieldException {
        if (!argumentState.containsKey(argument) || !data.containsKey(argument)) {
            throw new NoSuchFieldException(argument);
        }
        if (stateToType.get(argumentState.get(argument)) != Date.class) {
            throw new ClassCastException(argument);
        }

        DateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss");
        Date ret = null;

        try {
            ret = dateFormat.parse(data.get(argument).trim());
        } catch (ParseException e) {
            throw new ClassCastException(argument + " " + e.getMessage());
        }

        return ret;
    }

    public UUID getValueAsUUID(String argument) throws ClassCastException, NoSuchFieldException {
        if (!argumentState.containsKey(argument) || !data.containsKey(argument)) {
            throw new NoSuchFieldException(argument);
        }
        if (stateToType.get(argumentState.get(argument)) != UUID.class) {
            throw new ClassCastException(argument);
        }
        UUID ret = null;

        try {
            ret = UUID.fromString(data.get(argument).trim());
        } catch (IllegalArgumentException e) {
            throw new ClassCastException(argument + " " + e.getMessage());
        }

        return ret;
    }

}
