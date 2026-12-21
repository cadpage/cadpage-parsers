package net.anei.cadpage.parsers.SC;

import net.anei.cadpage.parsers.MsgInfo.Data;
import net.anei.cadpage.parsers.dispatch.DispatchA71Parser;

public class SCClarendonCountyBParser extends DispatchA71Parser {

  public SCClarendonCountyBParser() {
    super("CLARENDON COUNTY", "SC");
  }

  @Override
  public String getFilter() {
    return "no-reply@angeltracksoftware.com";
  }

  @Override
  public int getMapFlags() {
    return MAP_FLG_PREFER_GPS;
  }

  @Override
  protected boolean parseMsg(String body, Data data) {
    int pt = body.indexOf("\n--\n");
    if (pt >= 0) body = body.substring(0,pt).trim();
    if (!super.parseMsg(body, data)) return false;
    data.strCross = data.strCross.replace('@', '/');
    return data.strCall.length() > 0 && data.strAddress.length() > 0;
  }
}
