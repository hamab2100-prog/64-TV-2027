import "jsr:@supabase/functions-js/edge-runtime.d.ts";
const headers={"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"authorization, apikey, content-type","Access-Control-Allow-Methods":"POST, OPTIONS","Content-Type":"application/json","Cache-Control":"no-store"};
Deno.serve(async(req:Request)=>{
 if(req.method==="OPTIONS")return new Response("ok",{headers});
 return new Response(JSON.stringify({ok:false,error:"endpoint_deprecated",message:"Use media-catalog-api for metadata and playback-api for tokenized playback."}),{status:410,headers});
});