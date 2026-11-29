package de.crevio.fritzbox.tr064.api;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import de.crevio.fritzbox.tr064.api.beans.ActionType;
import de.crevio.fritzbox.tr064.api.beans.ArgumentListType;
import de.crevio.fritzbox.tr064.api.beans.ArgumentType;
import de.crevio.fritzbox.tr064.api.beans.ServiceType;
import de.crevio.fritzbox.tr064.api.beans.StateVariableType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ActionExecuteTest {

    private static final String SERVICE_TYPE = "urn:dslforum-org:service:Test:1";
    private static final String CONTROL_URL = "/upnp/control/test";

    @RegisterExtension
    static WireMockExtension wm = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private Action action;

    @BeforeEach
    void setUp() {
        FritzConnection connection = new FritzConnection("localhost", wm.getPort());

        ServiceType serviceType = new ServiceType();
        serviceType.setServiceType(SERVICE_TYPE);
        serviceType.setControlURL(CONTROL_URL);

        List<StateVariableType> stateVariables = List.of(
                stateVariable("Text", "string"),
                stateVariable("Number", "ui4"),
                stateVariable("Flag", "boolean"),
                stateVariable("Timestamp", "dateTime"),
                stateVariable("Id", "uuid"));

        ArgumentListType arguments = new ArgumentListType();
        arguments.getArgument().addAll(List.of(
                argument("NewText", "in", "Text"),
                argument("NewNumber", "in", "Number"),
                argument("NewFlag", "in", "Flag"),
                argument("NewTimestamp", "in", "Timestamp"),
                argument("NewId", "in", "Id"),
                argument("NewResult", "out", "Text")));

        ActionType actionType = new ActionType();
        actionType.setName("SetAll");
        actionType.setArgumentList(arguments);

        action = new Action(actionType, stateVariables, connection, serviceType);
    }

    private static StateVariableType stateVariable(String name, String dataType) {
        StateVariableType variable = new StateVariableType();
        variable.setName(name);
        variable.setDataType(dataType);
        return variable;
    }

    private static ArgumentType argument(String name, String direction, String stateVariable) {
        ArgumentType argument = new ArgumentType();
        argument.setName(name);
        argument.setDirection(direction);
        argument.setRelatedStateVariable(stateVariable);
        return argument;
    }

    private void stubSoapResponse(String body) {
        wm.stubFor(post(urlEqualTo(CONTROL_URL))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(body)));
    }

    private static String soapResponse(String content) {
        return """
                <?xml version="1.0"?>
                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
                  <s:Body>
                    <u:SetAllResponse xmlns:u="urn:dslforum-org:service:Test:1">
                      %s
                    </u:SetAllResponse>
                  </s:Body>
                </s:Envelope>
                """.formatted(content);
    }

    private static Map<String, Object> validArguments() {
        Calendar afternoon = Calendar.getInstance();
        afternoon.clear();
        afternoon.set(2024, Calendar.JANUARY, 15, 15, 30, 45);

        Map<String, Object> arguments = new HashMap<>();
        arguments.put("NewText", "hello");
        arguments.put("NewNumber", 42);
        arguments.put("NewFlag", true);
        arguments.put("NewTimestamp", afternoon.getTime());
        arguments.put("NewId", UUID.fromString("123e4567-e89b-12d3-a456-426614174000"));
        return arguments;
    }

    @Test
    void sendsSoapRequestToControlUrl() throws IOException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));

        action.execute(validArguments());

        wm.verify(postRequestedFor(urlEqualTo(CONTROL_URL))
                .withHeader("soapaction", equalTo(SERVICE_TYPE + "#SetAll"))
                .withHeader("content-type", containing("text/xml"))
                .withRequestBody(containing("SetAll"))
                .withRequestBody(containing(SERVICE_TYPE)));
    }

    @Test
    void serializesArgumentsBySoapDataType() throws IOException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));

        action.execute(validArguments());

        wm.verify(postRequestedFor(urlEqualTo(CONTROL_URL))
                .withRequestBody(containing("<NewText>hello</NewText>"))
                .withRequestBody(containing("<NewNumber>42</NewNumber>"))
                .withRequestBody(containing("<NewFlag>1</NewFlag>"))
                .withRequestBody(containing("<NewId>123e4567-e89b-12d3-a456-426614174000</NewId>")));
    }

    @Test
    void acceptsLongValuesForIntegerTypes() throws IOException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));
        Map<String, Object> arguments = validArguments();
        arguments.put("NewNumber", 4_294_967_295L);

        action.execute(arguments);

        wm.verify(postRequestedFor(urlEqualTo(CONTROL_URL))
                .withRequestBody(containing("<NewNumber>4294967295</NewNumber>")));
    }

    @Test
    void serializesFalseAsZero() throws IOException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));
        Map<String, Object> arguments = validArguments();
        arguments.put("NewFlag", false);

        action.execute(arguments);

        wm.verify(postRequestedFor(urlEqualTo(CONTROL_URL))
                .withRequestBody(containing("<NewFlag>0</NewFlag>")));
    }

    @Test
    void serializesDateTimeWith24HourClock() throws IOException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));

        action.execute(validArguments());

        wm.verify(postRequestedFor(urlEqualTo(CONTROL_URL))
                .withRequestBody(containing("<NewTimestamp>2024-01-15T15:30:45")));
    }

    @Test
    void parsesOutArgumentsFromResponse() throws IOException, NoSuchFieldException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));

        Response response = action.execute(validArguments());

        assertThat(response.getValueAsString("NewResult")).isEqualTo("ok");
    }

    @Test
    void rejectsOutArgumentAsInput() {
        Map<String, Object> arguments = validArguments();
        arguments.put("NewResult", "not allowed");

        assertThatThrownBy(() -> action.execute(arguments))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("NewResult is not In");
        wm.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void rejectsArgumentOfWrongType() {
        Map<String, Object> arguments = validArguments();
        arguments.put("NewNumber", "42");

        assertThatThrownBy(() -> action.execute(arguments))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageStartingWith("NewNumber has to be");
        wm.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void reportsMissingInArguments() {
        Map<String, Object> arguments = validArguments();
        arguments.remove("NewId");

        assertThatThrownBy(() -> action.execute(arguments))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("Missing In-Arguments: [NewId]");
    }

    @Test
    void wrapsUnparseableResponseInIOException() {
        stubSoapResponse("this is not a SOAP message");

        assertThatThrownBy(() -> action.execute(validArguments()))
                .isInstanceOf(IOException.class)
                .cause().isNotNull();
    }

    @Test
    void propagatesHttpErrors() {
        wm.stubFor(post(urlEqualTo(CONTROL_URL))
                .willReturn(aResponse().withStatus(500).withBody("UPnPError")));

        assertThatThrownBy(() -> action.execute(validArguments()))
                .isInstanceOf(IOException.class)
                .hasMessageStartingWith("500");
    }

    @Test
    void isInThrowsForUnknownArgument() {
        assertThatThrownBy(() -> action.isIn("Unknown"))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("Unknown");
    }

    @Test
    void getTypeOfArgumentThrowsForUnknownArgument() {
        assertThatThrownBy(() -> action.getTypeOfArgument("Unknown"))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("Unknown");
    }

    @Test
    void mapsSoapDataTypesToJavaTypes() {
        assertThat(action.getTypeOfArgument("NewText")).isEqualTo(String.class);
        assertThat(action.getTypeOfArgument("NewNumber")).isEqualTo(Integer.class);
        assertThat(action.getTypeOfArgument("NewFlag")).isEqualTo(Boolean.class);
        assertThat(action.getTypeOfArgument("NewTimestamp")).isEqualTo(Date.class);
        assertThat(action.getTypeOfArgument("NewId")).isEqualTo(UUID.class);
    }

    @Test
    void rejectsNullArgument() {
        Map<String, Object> arguments = validArguments();
        arguments.put("NewText", null);

        assertThatThrownBy(() -> action.execute(arguments))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("NewText must not be null");
        wm.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void acceptsSubclassOfDeclaredType() throws IOException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));
        Map<String, Object> arguments = validArguments();
        arguments.put("NewTimestamp", new java.sql.Timestamp(((Date) arguments.get("NewTimestamp")).getTime()));

        action.execute(arguments);

        wm.verify(postRequestedFor(urlEqualTo(CONTROL_URL))
                .withRequestBody(containing("<NewTimestamp>2024-01-15T15:30:45")));
    }

    @Test
    void sendsValuesOfUnknownDataTypesAsText() throws IOException {
        stubSoapResponse(soapResponse("<NewResult>ok</NewResult>"));
        Action blobAction = actionWithSingleInArgument("NewBlob", stateVariable("Blob", "bin.base64"));

        blobAction.execute(Map.of("NewBlob", "AQID"));

        wm.verify(postRequestedFor(urlEqualTo(CONTROL_URL))
                .withRequestBody(containing("<NewBlob>AQID</NewBlob>")));
    }

    @Test
    void rejectsNonTextValuesForUnknownDataTypes() {
        Action blobAction = actionWithSingleInArgument("NewBlob", stateVariable("Blob", "bin.base64"));

        assertThatThrownBy(() -> blobAction.execute(Map.of("NewBlob", new byte[] {1, 2, 3})))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessage("NewBlob has an unsupported data type and has to be passed as text, not byte[]");
        wm.verify(0, postRequestedFor(anyUrl()));
    }

    @Test
    void treatsMissingDataTypeAsUnknown() {
        Action action = actionWithSingleInArgument("NewValue", stateVariable("Value", null));

        assertThat(action.getTypeOfArgument("NewValue")).isNull();
    }

    @Test
    void reportsSoapBuildFailuresAsIOException() {
        Action invalidName = actionWithSingleInArgument("1Invalid", stateVariable("Text", "string"));

        assertThatThrownBy(() -> invalidName.execute(Map.of("1Invalid", "x")))
                .isInstanceOf(IOException.class)
                .hasMessage("Could not build SOAP request for SetOne");
        wm.verify(0, postRequestedFor(anyUrl()));
    }

    private Action actionWithSingleInArgument(String argumentName, StateVariableType stateVariable) {
        ArgumentListType arguments = new ArgumentListType();
        arguments.getArgument().add(argument(argumentName, "in", stateVariable.getName()));
        ActionType actionType = new ActionType();
        actionType.setName("SetOne");
        actionType.setArgumentList(arguments);

        ServiceType serviceType = new ServiceType();
        serviceType.setServiceType(SERVICE_TYPE);
        serviceType.setControlURL(CONTROL_URL);

        return new Action(actionType, List.of(stateVariable),
                new FritzConnection("localhost", wm.getPort()), serviceType);
    }

    @Test
    void toleratesUnknownDataTypes() {
        ArgumentListType arguments = new ArgumentListType();
        arguments.getArgument().add(argument("NewBlob", "out", "Blob"));
        ActionType actionType = new ActionType();
        actionType.setName("GetBlob");
        actionType.setArgumentList(arguments);

        Action blobAction = new Action(actionType, List.of(stateVariable("Blob", "bin.base64")),
                new FritzConnection("localhost", wm.getPort()), new ServiceType());

        assertThat(blobAction.getTypeOfArgument("NewBlob")).isNull();
        assertThat(blobAction.toString()).startsWith("GetBlob:").contains("NewBlob out");
    }
}
