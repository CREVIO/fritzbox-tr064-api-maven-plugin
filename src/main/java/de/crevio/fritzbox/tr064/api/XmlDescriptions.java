/*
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
 */
package de.crevio.fritzbox.tr064.api;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.StreamReaderDelegate;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.UnmarshalException;
import jakarta.xml.bind.annotation.XmlRootElement;

/**
 * Reads device and service descriptions into the TR-064 beans.
 * <p>
 * TR-064 descriptions ({@code tr64desc.xml}) use the {@code urn:dslforum-org} namespaces, while the UPnP IGD
 * descriptions ({@code igddesc.xml}) use the {@code urn:schemas-upnp-org} namespaces with the same structure.
 * The UPnP namespaces are mapped to their TR-064 counterparts while reading, so both are read with the same beans.
 */
final class XmlDescriptions {

    private static final Map<String, String> UPNP_TO_TR064 = Map.of(
            "urn:schemas-upnp-org:device-1-0", "urn:dslforum-org:device-1-0",
            "urn:schemas-upnp-org:service-1-0", "urn:dslforum-org:service-1-0");

    private XmlDescriptions() {
    }

    private static final Map<Class<?>, JAXBContext> CONTEXTS = new ConcurrentHashMap<>();

    /**
     * @throws UnmarshalException if the document's root element does not match the root element of {@code type}
     */
    private static final XMLInputFactory FACTORY = secureFactory();

    private static XMLInputFactory secureFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory;
    }

    static <T> T unmarshal(InputStream xml, Class<T> type) throws JAXBException {
        XMLStreamReader reader = null;
        try {
            reader = new NamespaceMappingReader(FACTORY.createXMLStreamReader(xml));
            JAXBElement<T> root = context(type).createUnmarshaller().unmarshal(reader, type);
            QName expected = rootElementName(type);
            if (!root.getName().equals(expected)) {
                throw new UnmarshalException("Expected root element " + expected + " but found " + root.getName());
            }
            return root.getValue();
        } catch (XMLStreamException e) {
            throw new JAXBException(e);
        } finally {
            close(reader);
        }
    }

    private static void close(XMLStreamReader reader) {
        if (reader != null) {
            try {
                reader.close();
            } catch (XMLStreamException e) {
                // the underlying stream is closed by the caller
            }
        }
    }

    private static JAXBContext context(Class<?> type) throws JAXBException {
        JAXBContext context = CONTEXTS.get(type);
        if (context == null) {
            context = JAXBContext.newInstance(type);
            JAXBContext existing = CONTEXTS.putIfAbsent(type, context);
            if (existing != null) {
                context = existing;
            }
        }
        return context;
    }

    private static QName rootElementName(Class<?> type) {
        XmlRootElement root = type.getAnnotation(XmlRootElement.class);
        return new QName(root.namespace(), root.name());
    }

    private static String map(String namespace) {
        return namespace == null ? null : UPNP_TO_TR064.getOrDefault(namespace, namespace);
    }

    private static final class NamespaceMappingReader extends StreamReaderDelegate {

        NamespaceMappingReader(XMLStreamReader reader) {
            super(reader);
        }

        @Override
        public String getNamespaceURI() {
            return map(super.getNamespaceURI());
        }

        @Override
        public String getNamespaceURI(int index) {
            return map(super.getNamespaceURI(index));
        }

        @Override
        public String getNamespaceURI(String prefix) {
            return map(super.getNamespaceURI(prefix));
        }

        @Override
        public String getAttributeNamespace(int index) {
            return map(super.getAttributeNamespace(index));
        }

        @Override
        public QName getName() {
            QName name = super.getName();
            return new QName(map(name.getNamespaceURI()), name.getLocalPart(), name.getPrefix());
        }

        @Override
        public QName getAttributeName(int index) {
            QName name = super.getAttributeName(index);
            return new QName(map(name.getNamespaceURI()), name.getLocalPart(), name.getPrefix());
        }
    }
}
