import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";
const headers={"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"authorization, apikey, content-type","Access-Control-Allow-Methods":"GET, OPTIONS","Content-Type":"application/json","Cache-Control":"no-store"};
const out=(status:number,body:unknown)=>new Response(JSON.stringify(body),{status,headers});
function key(name:string,legacy:string):string{
 const raw=Deno.env.get(name);
 if(raw){try{const j=JSON.parse(raw);if(typeof j.default==="string")return j.default;const v=Object.values(j).find(x=>typeof x==="string");if(typeof v==="string")return v;}catch{return raw;}}
 const v=Deno.env.get(legacy);if(v)return v;throw new Error("configuration_unavailable");
}
async function sha(value:string):Promise<string>{
 const digest=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(value));
 return Array.from(new Uint8Array(digest)).map(b=>b.toString(16).padStart(2,"0")).join("");
}
Deno.serve(async(req:Request)=>{
 if(req.method==="OPTIONS")return new Response("ok",{headers});
 if(req.method!=="GET")return out(405,{ok:false,error:"method_not_allowed"});
 try{
  const base=Deno.env.get("SUPABASE_URL");if(!base)throw new Error("configuration_unavailable");
  const publishable=key("SUPABASE_PUBLISHABLE_KEYS","SUPABASE_ANON_KEY");
  if(req.headers.get("apikey")!==publishable)return out(401,{ok:false,error:"invalid_api_key"});
  const url=new URL(req.url),section=(url.searchParams.get("section")??"").toLowerCase();
  if(!["movies","series"].includes(section))return out(400,{ok:false,error:"invalid_section"});
  const limit=Math.min(300,Math.max(1,Number(url.searchParams.get("limit"))||200));
  const db=createClient(base,key("SUPABASE_SECRET_KEYS","SUPABASE_SERVICE_ROLE_KEY"),{auth:{persistSession:false,autoRefreshToken:false,detectSessionInUrl:false}});
  const ip=req.headers.get("cf-connecting-ip")??req.headers.get("x-real-ip")??"shared-client-pool";
  const rateHash=await sha("media-catalog|"+ip);
  const {data:allowed,error:rateError}=await db.rpc("consume_live_playback_limit",{p_key_hash:rateHash,p_limit:60,p_window_seconds:60});
  if(rateError||allowed!==true)return out(429,{ok:false,error:"rate_limit_exceeded"});
  const {data,error}=await db.rpc("get_public_media_catalog",{p_section:section,p_limit:limit});
  if(error||!Array.isArray(data))return out(503,{ok:false,error:"catalog_unavailable"});
  const items=data.map((item:Record<string,unknown>)=>({
    id:item.id,type:item.content_type,title:item.title,original_title:item.original_title,
    description:item.description,poster_url:item.poster_url,backdrop_url:item.backdrop_url,
    year:item.year,language:item.language,country:item.country,genres:item.genres,
    duration_minutes:item.duration_minutes,season_count:item.season_count,
    episode_count:item.episode_count,featured:item.is_featured
  }));
  return out(200,{ok:true,section,items,count:items.length});
 }catch{return out(500,{ok:false,error:"internal_error"});}
});