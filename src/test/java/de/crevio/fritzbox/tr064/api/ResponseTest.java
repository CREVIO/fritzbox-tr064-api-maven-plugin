package de.crevio.fritzbox.tr064.api;

import jakarta.xml.soap.MessageFactory;
import jakarta.xml.soap.SOAPException;
import jakarta.xml.soap.SOAPMessage;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResponseTest {

    private static final String SOAP_TEMPLATE = """
            <?xml version="1.0"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
              <s:Header/>
              <s:Body>
                <u:TestResponse xmlns:u="urn:test">
                  %s
                </u:TestResponse>
              </s:Body>
            </s:Envelope>
            """;

    private SOAPMessage parseSoap(String body) throws IOException, SOAPException {
        String xml = SOAP_TEMPLATE.formatted(body);
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        return MessageFactory.newInstance().createMessage(null, new ByteArrayInputStream(bytes));
    }

    private Response buildResponse(String soapBody, Map<String, Type> stateToType, Map<String, String> argumentState)
            throws IOException, SOAPException {
        SOAPMessage msg = parseSoap(soapBody);
        try {
            return new Response(msg, stateToType, argumentState);
        } catch (SOAPException e) {
            throw new IOException(e);
        }
    }

    @Test
    void getValueAsString_returnsCorrectValue() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("ModelName", String.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewModelName", "ModelName");

        Response response = buildResponse("<NewModelName>FRITZ!Box 7590</NewModelName>", stateToType, argumentState);

        assertThat(response).isNotNull();
        assertThat(response.getValueAsString("NewModelName")).isEqualTo("FRITZ!Box 7590");
    }

    @Test
    void getValueAsString_throwsNoSuchFieldException_whenArgumentMissing() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        Map<String, String> argumentState = new HashMap<>();

        Response response = buildResponse("", stateToType, argumentState);

        assertThatThrownBy(() -> response.getValueAsString("NonExistent"))
                .isInstanceOf(NoSuchFieldException.class);
    }

    @Test
    void getValueAsInteger_returnsCorrectValue() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("Counter", Integer.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewCounter", "Counter");

        Response response = buildResponse("<NewCounter>42</NewCounter>", stateToType, argumentState);

        assertThat(response.getValueAsInteger("NewCounter")).isEqualTo(42);
    }

    @Test
    void getValueAsInteger_throwsClassCastException_whenWrongType() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("Name", String.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewName", "Name");

        Response response = buildResponse("<NewName>hello</NewName>", stateToType, argumentState);

        assertThatThrownBy(() -> response.getValueAsInteger("NewName"))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void getValueAsInteger_throwsNoSuchFieldException_whenMissing() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        Map<String, String> argumentState = new HashMap<>();

        Response response = buildResponse("", stateToType, argumentState);

        assertThatThrownBy(() -> response.getValueAsInteger("NonExistent"))
                .isInstanceOf(NoSuchFieldException.class);
    }

    @Test
    void getValueAsBoolean_returnsTrue_forValueOne() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("Flag", Boolean.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewFlag", "Flag");

        Response response = buildResponse("<NewFlag>1</NewFlag>", stateToType, argumentState);

        assertThat(response.getValueAsBoolean("NewFlag")).isTrue();
    }

    @Test
    void getValueAsBoolean_returnsFalse_forValueZero() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("Flag", Boolean.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewFlag", "Flag");

        Response response = buildResponse("<NewFlag>0</NewFlag>", stateToType, argumentState);

        assertThat(response.getValueAsBoolean("NewFlag")).isFalse();
    }

    @Test
    void getValueAsBoolean_throwsClassCastException_forInvalidValue() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("Flag", Boolean.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewFlag", "Flag");

        Response response = buildResponse("<NewFlag>maybe</NewFlag>", stateToType, argumentState);

        assertThatThrownBy(() -> response.getValueAsBoolean("NewFlag"))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void getValueAsDate_returnsDate() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("Timestamp", Date.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewTimestamp", "Timestamp");

        Response response = buildResponse("<NewTimestamp>2024-01-15T10:30:00</NewTimestamp>", stateToType, argumentState);

        assertThat(response.getValueAsDate("NewTimestamp")).isNotNull();
        assertThat(response.getValueAsDate("NewTimestamp")).isInstanceOf(Date.class);
    }

    @Test
    void getValueAsUUID_returnsUUID() throws Exception {
        String uuidStr = "550e8400-e29b-41d4-a716-446655440000";
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("DeviceId", UUID.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewDeviceId", "DeviceId");

        Response response = buildResponse("<NewDeviceId>" + uuidStr + "</NewDeviceId>", stateToType, argumentState);

        assertThat(response.getValueAsUUID("NewDeviceId")).isEqualTo(UUID.fromString(uuidStr));
    }

    @Test
    void getData_returnsDataMap() throws Exception {
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put("Name", String.class);

        Map<String, String> argumentState = new HashMap<>();
        argumentState.put("NewName", "Name");

        Response response = buildResponse("<NewName>TestValue</NewName>", stateToType, argumentState);

        assertThat(response.getData()).isNotNull();
        assertThat(response.getData()).containsKey("NewName");
        assertThat(response.getData().get("NewName")).isEqualTo("TestValue");
    }

    private Response typedResponse(String element, String value, Type type) throws Exception {
        String stateVariable = element.substring("New".length());
        Map<String, Type> stateToType = new HashMap<>();
        stateToType.put(stateVariable, type);
        Map<String, String> argumentState = new HashMap<>();
        argumentState.put(element, stateVariable);
        return buildResponse(
                "<" + element + ">" + value + "</" + element + ">", stateToType, argumentState);
    }

    @Test
    void getSOAPMessage_returnsParsedMessage() throws Exception {
        Response response = typedResponse("NewName", "x", String.class);

        assertThat(response.getSOAPMessage().getSOAPBody().getTextContent()).contains("x");
    }

    @Test
    void readsAllValuesFromCompactSoapBody() throws Exception {
        String xml = "<?xml version=\"1.0\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body>"
                + "<u:TestResponse xmlns:u=\"urn:test\"><NewA>1</NewA><NewB>2</NewB></u:TestResponse>"
                + "</s:Body></s:Envelope>";
        SOAPMessage message = MessageFactory.newInstance()
                .createMessage(null, new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        Response response = new Response(message, new HashMap<>(), new HashMap<>());

        assertThat(response.getData()).containsEntry("NewA", "1").containsEntry("NewB", "2");
    }

    @Test
    void readsValuesOfPrefixedElementsByLocalName() throws Exception {
        String xml = "<?xml version=\"1.0\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body>"
                + "<u:TestResponse xmlns:u=\"urn:test\"><u:NewName>x</u:NewName></u:TestResponse>"
                + "</s:Body></s:Envelope>";
        SOAPMessage message = MessageFactory.newInstance()
                .createMessage(null, new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        Map<String, Type> stateToType = Map.of("Name", String.class);
        Map<String, String> argumentState = Map.of("NewName", "Name");

        Response response = new Response(message, stateToType, argumentState);

        assertThat(response.getValueAsString("NewName")).isEqualTo("x");
    }

    @Test
    void getValueAsString_throwsNoSuchFieldException_forUndeclaredArgument() throws Exception {
        Response response = buildResponse("<NewName>x</NewName>", new HashMap<>(), new HashMap<>());

        assertThatThrownBy(() -> response.getValueAsString("NewName"))
                .isInstanceOf(NoSuchFieldException.class);
    }

    @Test
    void getValueAsInteger_throwsClassCastException_forNonNumericValue() throws Exception {
        Response response = typedResponse("NewCounter", "many", Integer.class);

        assertThatThrownBy(() -> response.getValueAsInteger("NewCounter"))
                .isInstanceOf(ClassCastException.class)
                .hasMessageStartingWith("NewCounter");
    }

    @Test
    void getValueAsLong_readsIntegerAndStringTypes() throws Exception {
        assertThat(typedResponse("NewBytes", "4294967295", Integer.class).getValueAsLong("NewBytes"))
                .isEqualTo(4_294_967_295L);
        assertThat(typedResponse("NewBytes64", " 9223372036854775807 ", String.class).getValueAsLong("NewBytes64"))
                .isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void typedGettersIgnoreSurroundingWhitespace() throws Exception {
        UUID id = UUID.randomUUID();

        assertThat(typedResponse("NewCount", " 5\n", Integer.class).getValueAsInteger("NewCount")).isEqualTo(5);
        assertThat(typedResponse("NewFlag", " 1\n", Boolean.class).getValueAsBoolean("NewFlag")).isTrue();
        assertThat(typedResponse("NewDeviceId", " " + id + "\n", UUID.class).getValueAsUUID("NewDeviceId"))
                .isEqualTo(id);
        assertThat(typedResponse("NewTimestamp", " 2024-01-15T10:30:00\n", Date.class).getValueAsDate("NewTimestamp"))
                .isNotNull();
    }

    @Test
    void getValueAsString_keepsWhitespace() throws Exception {
        assertThat(typedResponse("NewSSID", " my wifi ", String.class).getValueAsString("NewSSID"))
                .isEqualTo(" my wifi ");
    }

    @Test
    void getValueAsLong_throwsClassCastException_forNonNumericValue() throws Exception {
        Response response = typedResponse("NewBytes64", "n/a", String.class);

        assertThatThrownBy(() -> response.getValueAsLong("NewBytes64"))
                .isInstanceOf(ClassCastException.class)
                .hasMessageStartingWith("NewBytes64");
    }

    @Test
    void getValueAsLong_throwsClassCastException_whenWrongType() throws Exception {
        Response response = typedResponse("NewFlag", "1", Boolean.class);

        assertThatThrownBy(() -> response.getValueAsLong("NewFlag"))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void getValueAsLong_throwsNoSuchFieldException_whenMissing() throws Exception {
        Response response = typedResponse("NewBytes", "1", Integer.class);

        assertThatThrownBy(() -> response.getValueAsLong("NewOther"))
                .isInstanceOf(NoSuchFieldException.class);
    }

    @Test
    void getValueAsBoolean_acceptsTrueAndFalseLiterals() throws Exception {
        assertThat(typedResponse("NewFlag", "TRUE", Boolean.class).getValueAsBoolean("NewFlag")).isTrue();
        assertThat(typedResponse("NewFlag", "false", Boolean.class).getValueAsBoolean("NewFlag")).isFalse();
    }

    @Test
    void getValueAsBoolean_throwsClassCastException_whenWrongType() throws Exception {
        Response response = typedResponse("NewFlag", "1", String.class);

        assertThatThrownBy(() -> response.getValueAsBoolean("NewFlag"))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void getValueAsBoolean_throwsNoSuchFieldException_whenMissing() throws Exception {
        Response response = typedResponse("NewFlag", "1", Boolean.class);

        assertThatThrownBy(() -> response.getValueAsBoolean("NewOther"))
                .isInstanceOf(NoSuchFieldException.class);
    }

    @Test
    void getValueAsDate_readsAfternoonTimes() throws Exception {
        Response response = typedResponse("NewTimestamp", "2024-01-15T15:30:45", Date.class);

        Calendar calendar = Calendar.getInstance();
        calendar.setTime(response.getValueAsDate("NewTimestamp"));

        assertThat(calendar.get(Calendar.HOUR_OF_DAY)).isEqualTo(15);
        assertThat(calendar.get(Calendar.MINUTE)).isEqualTo(30);
        assertThat(calendar.get(Calendar.SECOND)).isEqualTo(45);
    }

    @Test
    void getValueAsDate_throwsClassCastException_forUnparseableValue() throws Exception {
        Response response = typedResponse("NewTimestamp", "yesterday", Date.class);

        assertThatThrownBy(() -> response.getValueAsDate("NewTimestamp"))
                .isInstanceOf(ClassCastException.class)
                .hasMessageStartingWith("NewTimestamp");
    }

    @Test
    void getValueAsDate_throwsClassCastException_whenWrongType() throws Exception {
        Response response = typedResponse("NewTimestamp", "2024-01-15T10:30:00", String.class);

        assertThatThrownBy(() -> response.getValueAsDate("NewTimestamp"))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void getValueAsDate_throwsNoSuchFieldException_whenMissing() throws Exception {
        Response response = typedResponse("NewTimestamp", "2024-01-15T10:30:00", Date.class);

        assertThatThrownBy(() -> response.getValueAsDate("NewOther"))
                .isInstanceOf(NoSuchFieldException.class);
    }

    @Test
    void getValueAsUUID_throwsClassCastException_forInvalidValue() throws Exception {
        Response response = typedResponse("NewDeviceId", "not-a-uuid", UUID.class);

        assertThatThrownBy(() -> response.getValueAsUUID("NewDeviceId"))
                .isInstanceOf(ClassCastException.class)
                .hasMessageStartingWith("NewDeviceId");
    }

    @Test
    void getValueAsUUID_throwsClassCastException_whenWrongType() throws Exception {
        Response response = typedResponse("NewDeviceId", UUID.randomUUID().toString(), String.class);

        assertThatThrownBy(() -> response.getValueAsUUID("NewDeviceId"))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void getValueAsUUID_throwsNoSuchFieldException_whenMissing() throws Exception {
        Response response = typedResponse("NewDeviceId", UUID.randomUUID().toString(), UUID.class);

        assertThatThrownBy(() -> response.getValueAsUUID("NewOther"))
                .isInstanceOf(NoSuchFieldException.class);
    }
}
