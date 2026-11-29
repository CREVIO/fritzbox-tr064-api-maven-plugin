package de.crevio.fritzbox.tr064.api;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import jakarta.xml.bind.JAXBException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FritzConnectionTest {

    @RegisterExtension
    static WireMockExtension wm = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @RegisterExtension
    static WireMockExtension other = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private String host;
    private int port;

    @BeforeEach
    void setUp() {
        host = "localhost";
        port = wm.getPort();
        stubScpds();
    }

    private void stubScpds() {
        wm.stubFor(get(urlEqualTo("/deviceconfigSCPD.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/deviceconfigSCPD.xml"))));

        wm.stubFor(get(urlEqualTo("/userInterfaceSCPD.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/userInterfaceSCPD.xml"))));

        wm.stubFor(get(urlEqualTo("/any.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/anySCPD.xml"))));

        wm.stubFor(get(urlEqualTo("/igdconnSCPD.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/igdconnSCPD.xml"))));
    }

    private byte[] loadFixture(String path) {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(path)) {
            if (is == null) {
                throw new IllegalStateException("Fixture not found: " + path);
            }
            return is.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load fixture: " + path, e);
        }
    }

    @Test
    void authenticatedConnectionLoadsServices() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        assertThat(fc.getServices()).isNotEmpty();
    }

    @Test
    void getServiceByName() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        assertThat(fc.getService("DeviceConfig:1")).isNotNull();
    }

    @Test
    void unknownServiceReturnsNull() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        assertThat(fc.getService("NoSuchService:1")).isNull();
    }

    @Test
    void nonOkHttpResponseThrowsIOException() {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(500)
                        .withBody("Internal Server Error")));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");

        assertThatThrownBy(fc::init)
                .isInstanceOf(IOException.class);
    }

    @Test
    void emptyResponseBodyThrowsIOException() {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");

        assertThatThrownBy(fc::init)
                .isInstanceOf(IOException.class)
                .hasMessage("Empty response body for GET /tr64desc.xml");
    }

    @Test
    void authenticatesWithDigestWhenChallenged() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .atPriority(1)
                .withHeader("Authorization", matching("Digest "
                        + "(?=.*username=\"admin\")"
                        + "(?=.*realm=\"F!Box SOAP-Auth\")"
                        + "(?=.*nonce=\"F758BE72FB999CEA\")"
                        + "(?=.*qop=auth).*"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .atPriority(2)
                .willReturn(aResponse()
                        .withStatus(401)
                        .withHeader("WWW-Authenticate",
                                "Digest realm=\"F!Box SOAP-Auth\", nonce=\"F758BE72FB999CEA\", qop=\"auth\"")));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        assertThat(fc.getServices()).isNotEmpty();
        wm.verify(1, getRequestedFor(urlEqualTo("/tr64desc.xml"))
                .withoutHeader("Authorization"));
        wm.verify(getRequestedFor(urlEqualTo("/tr64desc.xml"))
                .withHeader("Authorization", matching("Digest .*")));
        wm.verify(0, anyRequestedFor(anyUrl())
                .withHeader("Authorization", matching("Basic .*")));
    }

    @Test
    void doesNotSendCredentialsWithoutChallenge() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        wm.verify(0, anyRequestedFor(anyUrl())
                .withHeader("Authorization", matching(".*")));
    }

    @Test
    void doesNotSendCredentialsToOtherHosts() {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(302)
                        .withHeader("Location", "http://127.0.0.1:" + port + "/elsewhere.xml")));
        wm.stubFor(get(urlEqualTo("/elsewhere.xml"))
                .willReturn(aResponse()
                        .withStatus(401)
                        .withHeader("WWW-Authenticate",
                                "Digest realm=\"Elsewhere\", nonce=\"0123456789ABCDEF\", qop=\"auth\"")));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");

        assertThatThrownBy(fc::init)
                .isInstanceOf(IOException.class)
                .hasMessageStartingWith("401");
        wm.verify(getRequestedFor(urlEqualTo("/elsewhere.xml")));
        wm.verify(0, anyRequestedFor(anyUrl())
                .withHeader("Authorization", matching(".*")));
    }

    @Test
    void doesNotSendCredentialsToOtherPorts() {
        other.stubFor(get(urlEqualTo("/elsewhere.xml"))
                .willReturn(aResponse()
                        .withStatus(401)
                        .withHeader("WWW-Authenticate",
                                "Digest realm=\"Elsewhere\", nonce=\"0123456789ABCDEF\", qop=\"auth\"")));
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(302)
                        .withHeader("Location", "http://" + host + ":" + other.getPort() + "/elsewhere.xml")));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");

        assertThatThrownBy(fc::init)
                .isInstanceOf(IOException.class)
                .hasMessageStartingWith("401");
        other.verify(getRequestedFor(urlEqualTo("/elsewhere.xml")));
        other.verify(0, anyRequestedFor(anyUrl())
                .withHeader("Authorization", matching(".*")));
    }

    @Test
    void refusesBasicChallenge() {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(401)
                        .withHeader("WWW-Authenticate", "Basic realm=\"F!Box SOAP-Auth\"")));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");

        assertThatThrownBy(fc::init)
                .isInstanceOf(IOException.class)
                .hasMessageStartingWith("401");
        wm.verify(0, anyRequestedFor(anyUrl())
                .withHeader("Authorization", matching(".*")));
    }

    @Test
    void authenticatesSoapActionWithDigestWhenChallenged() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));
        wm.stubFor(post(urlEqualTo("/upnp/control/deviceconfig"))
                .atPriority(1)
                .withHeader("Authorization", matching("Digest (?=.*username=\"admin\").*"))
                .withRequestBody(containing("Reboot"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/soap-reboot-response.xml"))));
        wm.stubFor(post(urlEqualTo("/upnp/control/deviceconfig"))
                .atPriority(2)
                .willReturn(aResponse()
                        .withStatus(401)
                        .withHeader("WWW-Authenticate",
                                "Digest realm=\"F!Box SOAP-Auth\", nonce=\"F758BE72FB999CEA\", qop=\"auth\"")));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        Response response = fc.getService("DeviceConfig:1").getAction("Reboot").execute();

        assertThat(response).isNotNull();
        wm.verify(1, postRequestedFor(urlEqualTo("/upnp/control/deviceconfig"))
                .withoutHeader("Authorization"));
        wm.verify(1, postRequestedFor(urlEqualTo("/upnp/control/deviceconfig"))
                .withHeader("Authorization", matching("Digest .*")));
    }

    @Test
    void executeRebootAction() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));

        wm.stubFor(post(urlEqualTo("/upnp/control/deviceconfig"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/soap-reboot-response.xml"))));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        Service service = fc.getService("DeviceConfig:1");
        assertThat(service).isNotNull();

        Action reboot = service.getAction("Reboot");
        assertThat(reboot).isNotNull();

        Response response = reboot.execute();
        assertThat(response).isNotNull();
    }

    @Test
    void unauthenticatedConnectionLoadsServicesViaIgdDesc() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/igddesc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/igddesc.xml"))));

        wm.stubFor(get(urlEqualTo("/igdicfgSCPD.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/igdicfgSCPD.xml"))));

        // No user/pwd → reads igddesc.xml
        FritzConnection fc = new FritzConnection(host, port);
        fc.init();

        assertThat(fc.getServices()).containsOnlyKeys(
                "Any:1", "WANCommonInterfaceConfig:1", "WANIPConnection:1");
        assertThat(fc.getService("Any:1").getActions()).isEmpty();
        assertThat(fc.getService("WANCommonInterfaceConfig:1").getActions())
                .containsOnlyKeys("GetCommonLinkProperties", "GetTotalBytesReceived", "GetAddonInfos");
        assertThat(fc.getService("WANIPConnection:1").getAction("GetStatusInfo").isOut("NewConnectionStatus"))
                .isTrue();
    }

    @Test
    void readsLargeUnsignedCountersAsLong() throws IOException, JAXBException, NoSuchFieldException {
        wm.stubFor(get(urlEqualTo("/igddesc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withBody(loadFixture("fixtures/igddesc.xml"))));
        wm.stubFor(get(urlEqualTo("/igdicfgSCPD.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withBody(loadFixture("fixtures/igdicfgSCPD.xml"))));
        wm.stubFor(post(urlEqualTo("/igdupnp/control/WANCommonIFC1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withBody("""
                                <?xml version="1.0"?>
                                <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
                                <s:Body>
                                <u:GetAddonInfosResponse xmlns:u="urn:schemas-upnp-org:service:WANCommonInterfaceConfig:1">
                                <NewTotalBytesReceived>3000000000</NewTotalBytesReceived>
                                <NewX_AVM_DE_TotalBytesReceived64>12345678901234</NewX_AVM_DE_TotalBytesReceived64>
                                </u:GetAddonInfosResponse>
                                </s:Body>
                                </s:Envelope>
                                """)));

        FritzConnection fc = new FritzConnection(host, port);
        fc.init();
        Response response = fc.getService("WANCommonInterfaceConfig:1").getAction("GetAddonInfos").execute();

        assertThat(response.getValueAsLong("NewTotalBytesReceived")).isEqualTo(3_000_000_000L);
        assertThat(response.getValueAsLong("NewX_AVM_DE_TotalBytesReceived64")).isEqualTo(12_345_678_901_234L);
        assertThatThrownBy(() -> response.getValueAsInteger("NewTotalBytesReceived"))
                .isInstanceOf(ClassCastException.class);
    }

    @Test
    void executeGetInfoAction() throws IOException, JAXBException, NoSuchFieldException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));

        wm.stubFor(post(urlEqualTo("/upnp/control/deviceconfig"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/soap-getinfo-response.xml"))));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        Service service = fc.getService("DeviceConfig:1");
        assertThat(service).isNotNull();

        Action getInfo = service.getAction("GetInfo");
        assertThat(getInfo).isNotNull();

        Response response = getInfo.execute();
        assertThat(response).isNotNull();

        String modelName = response.getValueAsString("NewModelName");
        assertThat(modelName).isEqualTo("FRITZ!Box 7590");
    }

    @Test
    void executeGetCommonLinkProperties_withIntegerResponse() throws IOException, JAXBException, NoSuchFieldException {
        wm.stubFor(get(urlEqualTo("/igddesc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/igddesc.xml"))));

        wm.stubFor(get(urlEqualTo("/igdicfgSCPD.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/igdicfgSCPD.xml"))));

        wm.stubFor(post(urlEqualTo("/igdupnp/control/WANCommonIFC1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/soap-wanconfig-response.xml"))));

        FritzConnection fc = new FritzConnection(host, port);
        fc.init();

        Service service = fc.getService("WANCommonInterfaceConfig:1");
        assertThat(service).isNotNull();

        Action action = service.getAction("GetCommonLinkProperties");
        assertThat(action).isNotNull();

        Response response = action.execute();
        assertThat(response).isNotNull();

        String accessType = response.getValueAsString("NewWANAccessType");
        assertThat(accessType).isEqualTo("DSL");

        int bitRate = response.getValueAsInteger("NewLayer1UpstreamMaxBitRate");
        assertThat(bitRate).isEqualTo(50000);
    }

    @Test
    void getServices_returnsAllServices() throws IOException, JAXBException {
        wm.stubFor(get(urlEqualTo("/tr64desc.xml"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody(loadFixture("fixtures/tr64desc.xml"))));

        FritzConnection fc = new FritzConnection(host, port, "admin", "secret");
        fc.init();

        assertThat(fc.getServices()).containsKey("DeviceConfig:1");
        assertThat(fc.getServices()).containsKey("UserInterface:1");
        assertThat(fc.getServices()).hasSize(2);
    }
}
