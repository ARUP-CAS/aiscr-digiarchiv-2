package cz.inovatika.arup.digiarchiv.web4;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.apache.commons.io.IOUtils;
import org.apache.commons.mail.SimpleEmail;
import org.json.JSONObject;

/**
 *
 * @author alberto
 */
@WebServlet(name = "FeedbackServlet", urlPatterns = {"/feedback"})
public class FeedbackServlet extends HttpServlet {

  public static final Logger LOGGER = Logger.getLogger(FeedbackServlet.class.getName());

  /**
   * Processes requests for both HTTP <code>GET</code> and <code>POST</code>
   * methods.
   *
   * @param request servlet request
   * @param response servlet response
   * @throws ServletException if a servlet-specific error occurs
   * @throws IOException if an I/O error occurs
   */
  protected void processRequest(HttpServletRequest request, HttpServletResponse response)
          throws ServletException, IOException {
    response.setContentType("application/json;charset=UTF-8");
    JSONObject js = new JSONObject(IOUtils.toString(request.getInputStream(), "UTF-8"));

    try {
      if (canSend(js, request, response)) {
        String systemMail = Options.getInstance().getJSONObject("mail").getString("destMail");
        String senderMail = LoginServlet.user(request).optString("email", js.getString("mail"));
        JSONObject r = sendMail(js.getString("name"), senderMail, js.getString("text"), js.getString("ident_cely"), systemMail);
        if (LoginServlet.isLogged(request)) {
          sendMail(js.getString("name"), systemMail, js.getString("text"), js.getString("ident_cely"), senderMail).toString();
        }
        response.getWriter().println(r.toString());
//response.getWriter().println("{\"hasError\": false}");
      }
      AppState.writeFeedbackIP(request.getRemoteAddr());
    } catch (Exception ex) {
      LOGGER.log(Level.SEVERE, "", ex);
      response.setStatus(500);
      response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Feedback failed");
    }

  }

  private boolean isValid(JSONObject reCaptcha) {
    if (!reCaptcha.has("tokenProperties")) {
    LOGGER.log(Level.WARNING, "reCaptcha invalid: {0}", reCaptcha.toString(2));
      return false;
    }
    if (!reCaptcha.getJSONObject("tokenProperties").optBoolean("valid")) {
    LOGGER.log(Level.WARNING, "reCaptcha invalid: {0}", reCaptcha.toString(2));
      if (!"DUPE".equals(reCaptcha.getJSONObject("tokenProperties").optString("invalidReason"))) {
        // jenom povolime "DUPE". To znamena, v ramci session pouzit vicekrat jeden token
        return false;
      }
    }
    
    //Testujeme podle score
    return reCaptcha.getJSONObject("riskAnalysis").getDouble("score") > Options.getInstance().getClientConf().optDouble("reCaptchaScore", 0);
  }

  private boolean verify(JSONObject body) throws URISyntaxException, IOException, InterruptedException {
 
    String url = "https://recaptchaenterprise.googleapis.com/v1/projects/"
            + Options.getInstance().getString("reCaptchaProjectId")
            + "/assessments?key=" + Options.getInstance().getString("reCaptchaApiKey");
    HttpClient client = HttpClient.newHttpClient();
    HttpRequest request = HttpRequest.newBuilder()
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .uri(new URI(url))
            .build();
    HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
    JSONObject reCaptcha = new JSONObject(response.body());
    //System.out.println(reCaptcha);

    boolean valid = isValid(reCaptcha);
    if (!valid) {
      LOGGER.log(Level.WARNING, "reCaptcha invalid: {0}", reCaptcha.toString(2));
      return false;
    }
    return valid;
  }

  private boolean canSend(JSONObject body, HttpServletRequest request, HttpServletResponse response) throws IOException {

    try {

      // Check if IP call could run by time limits
      String ip = request.getRemoteAddr();
      long retryTime = AppState.canFeedbackInterval(ip);
      if (retryTime > 0) {
        response.setStatus(429); // 429 Too Many Requests
        response.addHeader("Retry-After", (int) Math.ceil(retryTime * .001) + "");
        // response.getWriter().print("Try in " + (int) Math.ceil(retryTime * .001) + " seconds.");
        JSONObject ret = new JSONObject().put("hasError", true).put("error", "send_mail_try_later").put("sec", (int) Math.ceil(retryTime * .001));
        response.getWriter().print(ret.toString());
        return false;
      }

      // Allow only with Recaptcha valid
      boolean valid = verify(body.getJSONObject("captcha"));
      if (!valid) {
        //  response.setStatus(412); // 412 PRECONDITION FAILED
        JSONObject ret = new JSONObject().put("hasError", true).put("error", "recaptcha_invalid");
        response.getWriter().print(ret.toString());
        return false;
      }

    } catch (Exception ex) {
      LOGGER.log(Level.SEVERE, "", ex);
      response.setStatus(500);
      response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Verification failed");
      return false;
    }
    return true;
  }

  private JSONObject sendMail(String fromName, String fromMail, String text, String ident_cely, String toMail) {
    JSONObject ret = new JSONObject();
    try {
      SimpleEmail email = new SimpleEmail();
      JSONObject mail = Options.getInstance().getJSONObject("mail");
      email.setHostName(mail.getString("smtp.host"));
      email.setSmtpPort(mail.getInt("smtp.port"));
      email.setCharset("utf-8");
      // email.setAuthentication(mail.getString("smtp.user"), mail.getString("smtp.pwd"));
      // email.setAuthenticator(new DefaultAuthenticator(mail.getString("smtp.user"), mail.getString("smtp.pwd")));
      // email.setSSLOnConnect(true);

      if (mail.has("smtp.starttls.enable")) {
        email.setSSLOnConnect(mail.getBoolean("smtp.starttls.enable"));
      }

      email.addTo(toMail);
      email.setFrom(fromMail, fromName);
      email.addReplyTo(fromMail);
      email.setSubject(mail.getString("subject") + ident_cely);
      email.setMsg("Komentář k záznamu " + Options.getInstance().getClientConf().getString("serverUrl") + "id/" + ident_cely + ":\n\n" + text);
      email.send();
      ret.put("hasError", false);
    } catch (Exception ex) {
      LOGGER.log(Level.SEVERE, "Error sending mail", ex);
      ret.put("hasError", true).put("error", "send_mail_error");
    }
    return ret;
  }

  // <editor-fold defaultstate="collapsed" desc="HttpServlet methods. Click on the + sign on the left to edit the code.">
  /**
   * Handles the HTTP <code>GET</code> method.
   *
   * @param request servlet request
   * @param response servlet response
   * @throws ServletException if a servlet-specific error occurs
   * @throws IOException if an I/O error occurs
   */
  @Override
  protected void doGet(HttpServletRequest request, HttpServletResponse response)
          throws ServletException, IOException {

    response.setStatus(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
    response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Method not allowed");
    //processRequest(request, response);
  }

  /**
   * Handles the HTTP <code>POST</code> method.
   *
   * @param request servlet request
   * @param response servlet response
   * @throws ServletException if a servlet-specific error occurs
   * @throws IOException if an I/O error occurs
   */
  @Override
  protected void doPost(HttpServletRequest request, HttpServletResponse response)
          throws ServletException, IOException {
    processRequest(request, response);
  }

  /**
   * Returns a short description of the servlet.
   *
   * @return a String containing servlet description
   */
  @Override
  public String getServletInfo() {
    return "Short description";
  }// </editor-fold>

}
