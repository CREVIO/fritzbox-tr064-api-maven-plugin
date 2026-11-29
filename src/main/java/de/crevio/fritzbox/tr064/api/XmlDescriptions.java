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

import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.StreamReaderDelegate;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;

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

    static <T> T unmarshal(InputStream xml, Class<T> type) throws JAXBException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        try {
            XMLStreamReader reader = new NamespaceMappingReader(factory.createXMLStreamReader(xml));
            return JAXBContext.newInstance(type).createUnmarshaller().unmarshal(reader, type).getValue();
        } catch (XMLStreamException e) {
            throw new JAXBException(e);
        }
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
