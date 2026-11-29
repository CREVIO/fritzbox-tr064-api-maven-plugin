/***********************************************************************************************************************
 *
 * javaAVMTR064 - open source Java TR-064 API
 *===========================================
 *
 * Copyright 2015 Marin Pollmann <pollmann.m@gmail.com>
 *

 *
 ***********************************************************************************************************************
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 *
 ***********************************************************************************************************************/
package de.crevio.fritzbox.tr064.api;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.w3c.dom.DOMException;

import de.crevio.fritzbox.tr064.api.beans.ActionType;
import de.crevio.fritzbox.tr064.api.beans.ArgumentType;
import de.crevio.fritzbox.tr064.api.beans.ServiceType;
import de.crevio.fritzbox.tr064.api.beans.StateVariableType;
import jakarta.xml.soap.MessageFactory;
import jakarta.xml.soap.SOAPBody;
import jakarta.xml.soap.SOAPBodyElement;
import jakarta.xml.soap.SOAPEnvelope;
import jakarta.xml.soap.SOAPException;
import jakarta.xml.soap.SOAPMessage;
import jakarta.xml.soap.SOAPPart;

public class Action {

    private Map<String, Type> stateToType;
    private Map<String, Boolean> argumentOut;
    private Map<String, String> argumentState;
    private String name;
    private ActionType actionXML;
    private FritzConnection connection;
    private ServiceType serviceXML;

    public Action(ActionType action, List<StateVariableType> stateVariableList, FritzConnection connection,
            ServiceType serviceXML) {
        this.actionXML = action;
        stateToType = new HashMap<String, Type>();
        argumentOut = new HashMap<String, Boolean>();
        argumentState = new HashMap<String, String>();
        name = actionXML.getName();
        this.connection = connection;
        this.serviceXML = serviceXML;
        for (StateVariableType s : stateVariableList) {
            String dataType = s.getDataType() != null ? s.getDataType() : "";
            Type type = null;
            if (dataType.equals("string")) {
                type = String.class;
            } else if (dataType.startsWith("ui") || dataType.startsWith("i")) {
                type = Integer.class;
            } else if (dataType.equals("boolean")) {
                type = Boolean.class;
            } else if (dataType.equals("dateTime")) {
                type = Date.class;
            } else if (dataType.equals("uuid")) {
                type = UUID.class;
            } else {
                System.err.println("UNKNOWNE TYPE:" + s.getDataType() + " " + s.getName() + "  " + actionXML.getName());
            }
            stateToType.put(s.getName(), type);
        }
        if (actionXML.getArgumentList() != null) {
            for (ArgumentType a : actionXML.getArgumentList().getArgument()) {
                String name = a.getName();
                argumentOut.put(name, a.getDirection().equals("out"));
                argumentState.put(name, a.getRelatedStateVariable());
            }
        }
    }

    public String toString() {
        String ret = getName() + ":";
        for (String argument : argumentOut.keySet()) {
            Type type = stateToType.get(argumentState.get(argument));
            ret += " " + argument + (argumentOut.get(argument) ? " out" : " in") + " "
                    + (type != null ? type.getTypeName() : "unknown");
        }

        return ret;
    }

    public String getName() {
        return name;
    }

    public Set<String> getArguments() {
        return argumentOut.keySet();
    }

    public boolean isOut(String argument) throws UnsupportedOperationException {
        if (!argumentOut.containsKey(argument)) {
            throw new UnsupportedOperationException(argument);
        }
        return argumentOut.get(argument);
    }

    public boolean isIn(String argument) throws UnsupportedOperationException {
        return !isOut(argument);
    }

    public Type getTypeOfArgument(String argument) throws UnsupportedOperationException {
        if (!argumentOut.containsKey(argument)) {
            throw new UnsupportedOperationException(argument);
        }
        return stateToType.get(argumentState.get(argument));
    }

    public Response execute() throws UnsupportedOperationException, IOException {
        return this.execute(null);
    }

    public Response execute(Map<String, Object> arguments) throws UnsupportedOperationException, IOException {
        Set<String> inArguments = new HashSet<String>();
        for (String a : argumentOut.keySet()) {
            if (!argumentOut.get(a)) {
                inArguments.add(a);
            }
        }
        if (arguments != null) {
            for (String a : arguments.keySet()) {
                Object parameter = arguments.get(a);
                if (!argumentOut.containsKey(a)) {
                    throw new UnsupportedOperationException(a + " is not an Argument for " + this.name);
                }
                if (argumentOut.get(a)) {
                    throw new UnsupportedOperationException(a + " is not In");
                }
                if (parameter == null) {
                    throw new UnsupportedOperationException(a + " must not be null");
                }
                Class<?> type = (Class<?>) this.getTypeOfArgument(a);
                if (type == null && !(parameter instanceof CharSequence)) {
                    throw new UnsupportedOperationException(a + " has an unsupported data type and has to be"
                            + " passed as text, not " + parameter.getClass().getSimpleName());
                }
                if (type != null && !isAssignable(type, parameter)) {
                    throw new UnsupportedOperationException(a + " has to be " + type.getSimpleName()
                            + ". Cast not possible: " + parameter.getClass().getSimpleName());
                }
                inArguments.remove(a);
            }

        }
        if (inArguments.size() > 0) {
            throw new UnsupportedOperationException("Missing In-Arguments: " + inArguments);
        }
        String message;
        try {
            MessageFactory factory = MessageFactory.newInstance();
            SOAPMessage soapMsg = factory.createMessage();
            SOAPPart part = soapMsg.getSOAPPart();
            SOAPEnvelope envelope = part.getEnvelope();
            SOAPBody body = envelope.getBody();
            envelope.setEncodingStyle("http://schemas.xmlsoap.org/soap/encoding/");
            SOAPBodyElement element = body.addBodyElement(envelope.createName(this.name, "u",
                    serviceXML.getServiceType()));
            if (arguments != null) {
                for (String key : arguments.keySet()) {
                    element.addChildElement(key).addTextNode(valueToSOAPString(key, arguments.get(key)));
                }
            }
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            soapMsg.writeTo(stream);
            message = stream.toString(StandardCharsets.UTF_8);
        } catch (SOAPException | DOMException e) {
            throw new IOException("Could not build SOAP request for " + this.name, e);
        }

        HttpEntity httpEntity = new StringEntity(message, StandardCharsets.UTF_8);

        return getMessage(connection.getSOAPXMLIS(serviceXML.getControlURL(),
                serviceXML.getServiceType() + "#" + this.getName(), httpEntity));
    }

    /**
     * Integer data types also accept {@code Long} values, as unsigned 32-bit values ({@code ui4}) can exceed
     * {@link Integer#MAX_VALUE}.
     */
    private static boolean isAssignable(Class<?> type, Object value) {
        return type.isInstance(value) || (type == Integer.class && value instanceof Long);
    }

    private String valueToSOAPString(String name, Object value) {
        Class<?> classOfValue = (Class<?>) this.getTypeOfArgument(name);
        String ret = String.valueOf(value);

        if (classOfValue == String.class) {
            ret = (String) value;
        } else if (classOfValue == Integer.class) {
            ret = String.valueOf(((Number) value).longValue());

        } else if (classOfValue == Boolean.class) {
            boolean tmp = (Boolean) value;
            ret = tmp ? "1" : "0";

        } else if (classOfValue == Date.class) {
            Date tmp = (Date) value;
            String dateFormat = "yyyy-MM-dd'T'HH:mm:ss'Z'";
            DateFormat lDateFormat = new SimpleDateFormat(dateFormat);
            ret = lDateFormat.format(tmp);
        } else if (classOfValue == UUID.class) {
            UUID tmp = (UUID) value;
            ret = tmp.toString();
        }

        return ret;
    }

    private Response getMessage(InputStream soapxmlis) throws IOException {
        SOAPMessage response = null;
        Response ret = null;

        try {
            response = MessageFactory.newInstance().createMessage(null, soapxmlis);
        } catch (IOException | SOAPException e) {
            throw new IOException(e.getMessage(), e);
        }

        if (response == null) {
            return null;
        }

        try {
            ret = new Response(response, stateToType, argumentState);
        } catch (SOAPException e) {
            throw new IOException(e.getMessage(), e);
        }
        return ret;

    }

}
