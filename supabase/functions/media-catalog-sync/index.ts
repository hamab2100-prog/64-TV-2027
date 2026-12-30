import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
};
const reply = (status:number, body:unknown) => new Response(JSON.stringify(body), {status,headers:cors});
function readSecret(name:string, legacy:string):string {
  const raw=Deno.env.get(name);
  if(raw){try{const obj=JSON.parse(raw);if(typeof obj.default==="string")return obj.default;const v=Object.values(obj).find(x=>typeof x==="string");if(typeof v==="string")return v;}catch{return raw;}}
  const old=Deno.env.get(legacy);if(old)return old;throw new Error("server_configuration_unavailable");
}
function safeCatalogUrl(raw:string):URL|null {
  try{const u=new URL(raw);if(u.protocol!=="https:"||u.username||u.password||u.port||u.hostname.toLowerCase()!=="raw.githubusercontent.com"||u.pathname.split("/").filter(Boolean).length<4)return null;return u;}catch{return null;}
}
function mediaArray(root:unknown, section:string):unknown[] {
  if(Array.isArray(root))return root;
  if(!root||typeof root!=="object")return [];
  const o=root as Record<string,unknown>;
  const keys=section==="movies"?["movies","videos","items","results","data"]:["series","shows","items","results","data"];
  for(const k of keys)if(Array.isArray(o[k]))return o[k] as unknown[];
  return [];
}
function str(v:unknown,max=200):string{return String(v??"").trim().slice(0,max);}
function safeHeaders(v:unknown):Record<string,string>{
  if(!v||typeof v!=="object"||Array.isArray(v))return {};
  const out:Record<string,string>={};
  for(const [k,val] of Object.entries(v as Record<string,unknown>).slice(0,10)){
    const name=k.trim(),value=str(val,512);
    if(/^[A-Za-z0-9-]{1,64}$/.test(name)&&value&&!/^(host|content-length|connection|transfer-encoding|proxy-)/i.test(name))out[name]=value;
  }
  return out;
}
async function readJson(url:URL):Promise<unknown>{
  const r=await fetch(url,{redirect:"manual",signal:AbortSignal.timeout(12000),headers:{Accept:"application/json"}});
  if(!r.ok||[301,302,303,307,308].includes(r.status))throw new Error("catalog_unavailable");
  const bytes=new Uint8Array(await r.arrayBuffer());if(bytes.length>1_500_000)throw new Error("catalog_too_large");
  return JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(bytes).replace(/^\uFEFF/,""));
}
Deno.serve(async(req:Request)=>{
  if(req.method==="OPTIONS")return new Response("ok",{headers:cors});
  if(req.method!=="POST")return reply(405,{ok:false,error:"method_not_allowed"});
  try{
    const url=Deno.env.get("SUPABASE_URL");if(!url)throw new Error("server_configuration_unavailable");
    const anon=readSecret("SUPABASE_PUBLISHABLE_KEYS","SUPABASE_ANON_KEY");
    if(req.headers.get("apikey")!==anon)return reply(401,{ok:false,error:"invalid_api_key"});
    const bearer=req.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i)?.[1];
    if(!bearer)return reply(401,{ok:false,error:"admin_session_required"});
    const auth=createClient(url,anon,{auth:{persistSession:false,autoRefreshToken:false,detectSessionInUrl:false}});
    const {data:userData,error:userError}=await auth.auth.getUser(bearer);
    if(userError||!userData.user)return reply(401,{ok:false,error:"invalid_session"});
    const secret=readSecret("SUPABASE_SECRET_KEYS","SUPABASE_SERVICE_ROLE_KEY");
    const db=createClient(url,secret,{auth:{persistSession:false,autoRefreshToken:false,detectSessionInUrl:false}});
    const {data:isAdmin,error:adminError}=await db.rpc("check_64tv_admin",{p_user_id:userData.user.id});
    if(adminError||!["owner","admin"].includes(String(isAdmin??"")))return reply(403,{ok:false,error:"admin_required"});
    const {data:rateAllowed,error:rateError}=await db.rpc("consume_64tv_admin_limit",{
      p_actor_id:userData.user.id,p_action:"media.catalog.sync",p_limit:4,p_window_seconds:60
    });
    if(rateError||rateAllowed!==true)return reply(429,{ok:false,error:"rate_limit_exceeded"});
    const raw=await req.text();if(raw.length>1024)return reply(413,{ok:false,error:"request_too_large"});
    let body:Record<string,unknown>;try{body=JSON.parse(raw);}catch{return reply(400,{ok:false,error:"invalid_json"});}
    const section=str(body.section,20).toLowerCase();
    if(!["movies","series"].includes(section))return reply(400,{ok:false,error:"invalid_section"});
    const {data:addons,error:addonError}=await db.rpc("get_approved_addon_sources",{p_section:section});
    if(addonError||!Array.isArray(addons))return reply(503,{ok:false,error:"addon_catalog_unavailable"});
    let saved=0,sources=0,skipped=0;
    for(const addon of addons){
      if(addon.source_type!=="json")continue;
      const source=safeCatalogUrl(String(addon.source_url??""));if(!source){skipped++;continue;}
      let root:unknown;try{root=await readJson(source);}catch{skipped++;continue;}
      const batch:Record<string,unknown>[]=[];
      const seen=new Set<string>();
      for(const [i,itemRaw] of mediaArray(root,section).slice(0,300).entries()){
        if(!itemRaw||typeof itemRaw!=="object"||Array.isArray(itemRaw))continue;
        const item=itemRaw as Record<string,unknown>;
        const stream=str(item.stream_url??item.streamUrl??item.url??item.link,2048);
        if(!/^https?:\/\//i.test(stream))continue;
        const title=str(item.title??item.name??item.label,200)||String(addon.name)+" "+(i+1);
        const year=Number(item.year)||null;
        const identity=(str(item.id??item.slug,180)||title.toLowerCase()+"|"+String(year??""));
        const dedupe=identity.toLowerCase()+"|"+stream.toLowerCase();
        if(seen.has(dedupe))continue;seen.add(dedupe);
        const genres=Array.isArray(item.genres)?item.genres.map(x=>str(x,60)).filter(Boolean).slice(0,12):[];
        batch.push({
          addon_id:addon.id,source_item_id:identity,content_type:section==="movies"?"movie":"series",
          title,original_title:str(item.original_title,200)||null,description:str(item.description??item.plot,4000)||null,
          poster_url:str(item.poster_url??item.poster??item.logo,2048)||null,
          backdrop_url:str(item.backdrop_url??item.backdrop,2048)||null,
          year,language:str(item.language,60)||null,country:str(item.country,80)||null,genres,
          duration_minutes:Number(item.duration_minutes??item.duration)||null,
          season_count:Number(item.season_count)||null,episode_count:Number(item.episode_count)||null,
          source_url:stream,request_headers:safeHeaders(item.headers??item.headers_json),
          quality_label:str(item.quality,40)||null,category_name:str(item.group_title??item.category??addon.name,120)
        });
      }
      for(let i=0;i<batch.length;i+=100){
        const {data,error}=await db.rpc("ingest_approved_media_batch",{p_items:batch.slice(i,i+100)});
        if(error){skipped+=Math.min(100,batch.length-i);continue;}
        saved+=Number(data?.saved??0);sources+=Number(data?.sources??0);skipped+=Number(data?.skipped??0);
      }
    }
    await db.rpc("log_64tv_security_event",{
      p_actor_id:userData.user.id,p_action:"media.catalog.sync",
      p_reason:"section="+section+"; saved="+saved+"; sources="+sources+"; skipped="+skipped,
      p_role:String(isAdmin)
    });
    return reply(200,{ok:true,section,addons_seen:addons.length,saved,sources,skipped});
  }catch{return reply(500,{ok:false,error:"internal_error"});}
});