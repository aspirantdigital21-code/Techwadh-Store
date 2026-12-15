#include <Jolt/Jolt.h>
#include <Jolt/RegisterTypes.h>
#include <Jolt/Core/Factory.h>
#include <Jolt/Core/TempAllocator.h>
#include <Jolt/Core/JobSystemSingleThreaded.h>
#include <Jolt/Physics/PhysicsSystem.h>
#include <Jolt/Physics/PhysicsSettings.h>
#include <Jolt/Physics/Body/Body.h>
#include <Jolt/Physics/Collision/Shape/BoxShape.h>
#include <Jolt/Physics/Collision/Shape/SphereShape.h>
#include <Jolt/Physics/Collision/Shape/MeshShape.h>
#include <Jolt/Physics/Collision/ShapeCast.h>
#include <Jolt/Physics/Collision/CollisionCollectorImpl.h>
#include <Jolt/Physics/Collision/NarrowPhaseQuery.h>
#include <Jolt/Physics/Body/BodyFilter.h>
#include <Jolt/Geometry/Triangle.h>
#include <Jolt/Physics/Collision/ContactListener.h>
#include <Jolt/Physics/Body/BodyCreationSettings.h>
#include <jni.h>
#include <vector>
#include <mutex>
#include <cmath>
#include <algorithm>
#include <memory>
using namespace JPH;
namespace {
std::once_flag init;
void initialize(){std::call_once(init,[]{RegisterDefaultAllocator();Factory::sInstance=new Factory();RegisterTypes();});}
struct Layers final: BroadPhaseLayerInterface {
 uint GetNumBroadPhaseLayers() const override{return 2;}
 BroadPhaseLayer GetBroadPhaseLayer(ObjectLayer l) const override{return BroadPhaseLayer(uint8(l));}
#if defined(JPH_EXTERNAL_PROFILE) || defined(JPH_PROFILE_ENABLED)
 const char *GetBroadPhaseLayerName(BroadPhaseLayer l) const override{return l==BroadPhaseLayer(0)?"Static":"Moving";}
#endif
};
struct Pairs final:ObjectLayerPairFilter {bool ShouldCollide(ObjectLayer a,ObjectLayer b)const override{return a==1||b==1;}};
struct Broad final:ObjectVsBroadPhaseLayerFilter{bool ShouldCollide(ObjectLayer a,BroadPhaseLayer b)const override{return a==1||b==BroadPhaseLayer(1);}};
struct Contacts final:ContactListener{
 bool ground=false;unsigned impacts=0;
 void observe(const Body&a,const Body&b,const ContactManifold&m){
  if(a.GetUserData()==1&&m.mWorldSpaceNormal.GetY()<-.45f)ground=true;
  if(b.GetUserData()==1&&m.mWorldSpaceNormal.GetY()>.45f)ground=true;
 }
 void OnContactAdded(const Body&a,const Body&b,const ContactManifold&m,ContactSettings&)override{observe(a,b,m);if(a.GetUserData()==1||b.GetUserData()==1)++impacts;}
 void OnContactPersisted(const Body&a,const Body&b,const ContactManifold&m,ContactSettings&)override{observe(a,b,m);}
};
struct World{
 Layers layers;Pairs pairs;Broad broad;Contacts contacts;
 TempAllocatorImpl temp{4*1024*1024};JobSystemSingleThreaded jobs{cMaxPhysicsJobs};
 PhysicsSystem physics;std::vector<BodyID> bodies,moving;BodyID ball;float radius,mass;
 struct Plank {BodyID id;RVec3 base;Quat rotation;float hz;bool released=false;};
 std::vector<Plank> planks;
 World(float r,float m):radius(r),mass(m){physics.Init(2048,0,8192,4096,layers,broad,pairs);physics.SetContactListener(&contacts);physics.SetGravity(Vec3(0,-9.81f,0));}
 ~World(){auto& b=physics.GetBodyInterface();for(auto id:bodies){b.RemoveBody(id);b.DestroyBody(id);}}
 bool box(const float*p){
  auto& b=physics.GetBodyInterface();
  bool k=p[10]>.5f&&p[10]<1.5f;bool collapsible=p[10]>1.5f;Vec3 half(p[3],p[4],p[5]);
  BodyCreationSettings s(new BoxShape(half,std::min(.018f,half.GetY()*.4f)),RVec3(p[0],p[1],p[2]),Quat(p[6],p[7],p[8],p[9]).Normalized(),k?EMotionType::Kinematic:EMotionType::Static,k?1:0);
  s.mAllowDynamicOrKinematic=collapsible;
  s.mFriction=p[11];s.mRestitution=.04f;s.mMotionQuality=EMotionQuality::Discrete;
  auto id=b.CreateAndAddBody(s,k?EActivation::Activate:EActivation::DontActivate);
  if(id.IsInvalid())return false;bodies.push_back(id);if(k)moving.push_back(id);if(collapsible)planks.push_back({id,RVec3(p[0],p[1],p[2]),s.mRotation,p[5],false});return true;
 }
 bool mesh(const float*p,size_t n){
  if(n==0)return true;if(n%9||n>250000)return false;
  TriangleList triangles;triangles.reserve(n/9);
  for(size_t i=0;i<n;i+=9){
   for(size_t j=0;j<9;j++)if(!std::isfinite(p[i+j]))return false;
   Vec3 a(p[i],p[i+1],p[i+2]),b(p[i+3],p[i+4],p[i+5]),c(p[i+6],p[i+7],p[i+8]);
   if((b-a).Cross(c-a).LengthSq()>1.e-9f)triangles.emplace_back(a,b,c);
  }
  if(triangles.empty())return false;
  MeshShapeSettings settings(triangles);auto shape=settings.Create();if(shape.HasError())return false;
  BodyCreationSettings body(shape.Get(),RVec3::sZero(),Quat::sIdentity(),EMotionType::Static,0);
  body.mFriction=.95f;
  auto id=physics.GetBodyInterface().CreateAndAddBody(body,EActivation::DontActivate);
  if(id.IsInvalid())return false;bodies.push_back(id);return true;
 }
 void releasePlanks(){
  auto& b=physics.GetBodyInterface();auto pos=b.GetPosition(ball);
  for(auto& p:planks)if(!p.released&&pos.GetZ()>p.base.GetZ()+p.hz+.8f){
   b.SetObjectLayer(p.id,1);b.SetMotionType(p.id,EMotionType::Dynamic,EActivation::Activate);
   b.SetLinearAndAngularVelocity(p.id,Vec3::sZero(),Vec3(.28f,0,0));p.released=true;
  }
 }
 void restorePlanks(){
  auto&b=physics.GetBodyInterface();
  for(auto&p:planks)if(p.released){
   b.SetMotionType(p.id,EMotionType::Static,EActivation::DontActivate);b.SetObjectLayer(p.id,0);
   b.SetPositionAndRotation(p.id,p.base,p.rotation,EActivation::DontActivate);p.released=false;
  }
 }
 bool spawn(float x,float y,float z){
  auto& b=physics.GetBodyInterface();
  BodyCreationSettings s(new SphereShape(radius),RVec3(x,y,z),Quat::sIdentity(),EMotionType::Dynamic,1);
  s.mUserData=1;s.mFriction=.9f;s.mRestitution=.08f;s.mLinearDamping=.035f;s.mAngularDamping=.07f;
  s.mAllowSleeping=false;s.mMotionQuality=EMotionQuality::LinearCast;s.mMaxLinearVelocity=32;
  s.mOverrideMassProperties=EOverrideMassProperties::CalculateInertia;s.mMassPropertiesOverride.mMass=mass;
  s.mNumVelocityStepsOverride=12;s.mNumPositionStepsOverride=4;
  ball=b.CreateAndAddBody(s,EActivation::Activate);if(ball.IsInvalid())return false;bodies.push_back(ball);physics.OptimizeBroadPhase();return true;
 }
 void reset(float x,float y,float z){restorePlanks();auto& b=physics.GetBodyInterface();b.SetPositionAndRotation(ball,RVec3(x,y,z),Quat::sIdentity(),EActivation::Activate);b.SetLinearAndAngularVelocity(ball,Vec3::sZero(),Vec3::sZero());contacts.ground=false;}
 bool jump(float velocity){
  if(!contacts.ground||velocity<3.f||velocity>12.f)return false;
  auto& b=physics.GetBodyInterface();
  b.AddImpulse(ball,Vec3(0,mass*velocity,0));contacts.ground=false;return true;
 }
 bool rebase(const float* boxes,size_t n,float shift,const float* tris=nullptr,size_t triCount=0){
  auto& b=physics.GetBodyInterface();
  if(n%12||n>18000||!std::isfinite(shift)||shift<=0)return false;
  RVec3 pos=b.GetPosition(ball);Quat rot=b.GetRotation(ball);
  Vec3 v=b.GetLinearVelocity(ball),av=b.GetAngularVelocity(ball);
  struct Saved {RVec3 base,pos;Quat rot;Vec3 v,av;};
  std::vector<Saved> saved;
  for(auto&p:planks)if(p.released)saved.push_back({p.base-RVec3(0,0,shift),b.GetPosition(p.id)-RVec3(0,0,shift),b.GetRotation(p.id),b.GetLinearVelocity(p.id),b.GetAngularVelocity(p.id)});
  for(auto id:bodies)if(id!=ball){b.RemoveBody(id);b.DestroyBody(id);}
  bodies.clear();moving.clear();planks.clear();bodies.push_back(ball);
  b.SetPositionAndRotation(ball,pos-RVec3(0,0,shift),rot,EActivation::Activate);
  b.SetLinearAndAngularVelocity(ball,v,av);
  for(size_t i=0;i<n;i+=12)if(!box(boxes+i))return false;
  if(!mesh(tris,triCount))return false;
  for(auto&p:planks)for(auto&old:saved)if((p.base-old.base).LengthSq()<.001f){
   b.SetObjectLayer(p.id,1);b.SetMotionType(p.id,EMotionType::Dynamic,EActivation::Activate);
   b.SetPositionAndRotation(p.id,old.pos,old.rot,EActivation::Activate);b.SetLinearAndAngularVelocity(p.id,old.v,old.av);p.released=true;break;
  }
  physics.OptimizeBroadPhase();contacts.ground=false;return true;
 }
 void state(float*out){
  auto&b=physics.GetBodyInterface();RVec3 p=b.GetPosition(ball);Quat q=b.GetRotation(ball);Vec3 v=b.GetLinearVelocity(ball);
  out[0]=float(p.GetX());out[1]=float(p.GetY());out[2]=float(p.GetZ());
  out[3]=q.GetX();out[4]=q.GetY();out[5]=q.GetZ();out[6]=q.GetW();
  out[7]=v.GetX();out[8]=v.GetY();out[9]=v.GetZ();out[10]=contacts.ground?1:0;out[11]=float(contacts.impacts);
 }
 bool step(float dt,float ax,float az,const float*motion,size_t n,float*out,float ay=0.f,bool guided=false){
  auto& b=physics.GetBodyInterface();if(n!=moving.size()*7)return false;
  for(size_t i=0;i<moving.size();i++){const float*p=motion+i*7;b.MoveKinematic(moving[i],RVec3(p[0],p[1],p[2]),Quat(p[3],p[4],p[5],p[6]).Normalized(),dt);}
  float grip=contacts.ground?1.f:.17f;contacts.ground=false;
  Vec3 acceleration(guided?ax:ax*grip,guided?ay:0.f,guided?az:az*grip);
  b.AddForce(ball,acceleration*mass);
  auto result=physics.Update(dt,1,&temp,&jobs);
  if(result!=EPhysicsUpdateError::None)return false;releasePlanks();state(out);return true;
 }
 void bridgePoses(float*out){
  auto&b=physics.GetBodyInterface();size_t k=0;
  for(auto&p:planks){auto pos=b.GetPosition(p.id);auto q=b.GetRotation(p.id);out[k++]=float(pos.GetX());out[k++]=float(pos.GetY());out[k++]=float(pos.GetZ());out[k++]=q.GetX();out[k++]=q.GetY();out[k++]=q.GetZ();out[k++]=q.GetW();}
 }
 float probe(float x,float y,float z,float dx,float dy,float dz,float r){
  if(r<.1f||r>1.f)return 0.f;
  SphereShape shape(r);
  RShapeCast cast=RShapeCast::sFromWorldTransform(&shape,Vec3::sReplicate(1.f),RMat44::sTranslation(RVec3(x,y,z)),Vec3(dx,dy,dz));
  ShapeCastSettings settings;ClosestHitCollisionCollector<CastShapeCollector> collector;
  physics.GetNarrowPhaseQuery().CastShape(cast,settings,RVec3(x,y,z),collector,{}, {},IgnoreSingleBodyFilter(ball));
  return collector.HadHit()?std::clamp(collector.mHit.mFraction,0.f,1.f):1.f;
 }
};
World* w(jlong h){return reinterpret_cast<World*>(h);}
void fail(JNIEnv*e,const char*s){auto c=e->FindClass("java/lang/IllegalStateException");if(c)e->ThrowNew(c,s);}
}
extern "C" JNIEXPORT jlong JNICALL Java_com_techwadh_engine_TerraNative_create(JNIEnv*e,jobject,jfloatArray boxes,jfloat radius,jfloat mass){
 initialize();if(!boxes||radius<.35f||radius>.7f||mass<.5f||mass>10)return 0;
 int n=e->GetArrayLength(boxes);if(n%12||n>18000)return 0;
 std::vector<float>a(n);e->GetFloatArrayRegion(boxes,0,n,a.data());
 auto p=std::make_unique<World>(radius,mass);
 for(int i=0;i<n;i+=12){if(!p->box(a.data()+i)){fail(e,"Jolt box capacity");return 0;}}
 if(!p->spawn(0,radius+.035f,2.5f)){fail(e,"Jolt sphere creation");return 0;}
 return reinterpret_cast<jlong>(p.release());
}
extern "C" JNIEXPORT void JNICALL Java_com_techwadh_engine_TerraNative_destroy(JNIEnv*,jobject,jlong h){delete w(h);}
extern "C" JNIEXPORT void JNICALL Java_com_techwadh_engine_TerraNative_reset(JNIEnv*e,jobject,jlong h,jfloat x,jfloat y,jfloat z,jfloatArray out){
 if(!h||!out||e->GetArrayLength(out)!=12){fail(e,"Invalid native reset");return;}float a[12];w(h)->reset(x,y,z);w(h)->state(a);e->SetFloatArrayRegion(out,0,12,a);
}
extern "C" JNIEXPORT void JNICALL Java_com_techwadh_engine_TerraNative_step(JNIEnv*e,jobject,jlong h,jfloat dt,jfloat ax,jfloat az,jfloatArray motion,jfloatArray out){
 if(!h||!motion||!out||e->GetArrayLength(out)!=12||dt<=0||dt>.017f){fail(e,"Invalid native step");return;}
 auto n=e->GetArrayLength(motion);auto p=e->GetFloatArrayElements(motion,nullptr);float a[12];
 bool ok=p&&w(h)->step(dt,ax,az,p,n,a);if(p)e->ReleaseFloatArrayElements(motion,p,JNI_ABORT);
 if(!ok){fail(e,"Jolt update failed");return;}e->SetFloatArrayRegion(out,0,12,a);
}

extern "C" JNIEXPORT jboolean JNICALL Java_com_techwadh_engine_TerraNative_jump(JNIEnv*,jobject,jlong h,jfloat velocity){
 return h&&w(h)->jump(velocity)?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_techwadh_engine_TerraNative_rebase(JNIEnv*e,jobject,jlong h,jfloatArray boxes,jfloat shift,jfloatArray out){
 if(!h||!boxes||!out||e->GetArrayLength(out)!=12)return JNI_FALSE;
 int n=e->GetArrayLength(boxes);if(n%12||n>18000)return JNI_FALSE;
 std::vector<float>a(n);e->GetFloatArrayRegion(boxes,0,n,a.data());
 if(!w(h)->rebase(a.data(),n,shift))return JNI_FALSE;
 float b[12];w(h)->state(b);e->SetFloatArrayRegion(out,0,12,b);return JNI_TRUE;
}

extern "C" JNIEXPORT jlong JNICALL Java_com_techwadh_engine_TerraNative_createAdvanced(JNIEnv*e,jobject,jfloatArray boxes,jfloatArray triangles,jfloat radius,jfloat mass){
 initialize();if(!boxes||!triangles||radius<.35f||radius>.7f||mass<.5f||mass>10)return 0;
 int n=e->GetArrayLength(boxes),t=e->GetArrayLength(triangles);if(n%12||n>18000||t%9||t>250000)return 0;
 std::vector<float>a(n),v(t);e->GetFloatArrayRegion(boxes,0,n,a.data());if(t)e->GetFloatArrayRegion(triangles,0,t,v.data());
 auto p=std::make_unique<World>(radius,mass);
 for(int i=0;i<n;i+=12)if(!p->box(a.data()+i)){fail(e,"Advanced box creation");return 0;}
 if(!p->mesh(v.data(),t)||!p->spawn(0,radius+.035f,2.5f)){fail(e,"Advanced mesh or sphere creation");return 0;}
 return reinterpret_cast<jlong>(p.release());
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_techwadh_engine_TerraNative_rebaseAdvanced(JNIEnv*e,jobject,jlong h,jfloatArray boxes,jfloatArray triangles,jfloat shift,jfloatArray out){
 if(!h||!boxes||!triangles||!out||e->GetArrayLength(out)!=12)return JNI_FALSE;
 int n=e->GetArrayLength(boxes),t=e->GetArrayLength(triangles);if(n%12||n>18000||t%9||t>250000)return JNI_FALSE;
 std::vector<float>a(n),v(t);e->GetFloatArrayRegion(boxes,0,n,a.data());if(t)e->GetFloatArrayRegion(triangles,0,t,v.data());
 if(!w(h)->rebase(a.data(),n,shift,v.data(),t))return JNI_FALSE;
 float b[12];w(h)->state(b);e->SetFloatArrayRegion(out,0,12,b);return JNI_TRUE;
}
extern "C" JNIEXPORT void JNICALL Java_com_techwadh_engine_TerraNative_guidedStep(JNIEnv*e,jobject,jlong h,jfloat dt,jfloat ax,jfloat ay,jfloat az,jfloatArray motion,jfloatArray out){
 if(!h||!motion||!out||e->GetArrayLength(out)!=12||dt<=0||dt>.017f){fail(e,"Invalid guided step");return;}
 auto n=e->GetArrayLength(motion);auto p=e->GetFloatArrayElements(motion,nullptr);float a[12];
 bool ok=p&&w(h)->step(dt,ax,az,p,n,a,ay,true);if(p)e->ReleaseFloatArrayElements(motion,p,JNI_ABORT);
 if(!ok){fail(e,"Guided Jolt update failed");return;}e->SetFloatArrayRegion(out,0,12,a);
}
extern "C" JNIEXPORT void JNICALL Java_com_techwadh_engine_TerraNative_bridgePoses(JNIEnv*e,jobject,jlong h,jfloatArray out){
 if(!h||!out||size_t(e->GetArrayLength(out))!=w(h)->planks.size()*7){fail(e,"Invalid bridge pose array");return;}
 std::vector<float>a(w(h)->planks.size()*7);w(h)->bridgePoses(a.data());if(!a.empty())e->SetFloatArrayRegion(out,0,a.size(),a.data());
}
extern "C" JNIEXPORT jfloat JNICALL Java_com_techwadh_engine_TerraNative_probe(JNIEnv*,jobject,jlong h,jfloat x,jfloat y,jfloat z,jfloat dx,jfloat dy,jfloat dz,jfloat radius){
 return h?w(h)->probe(x,y,z,dx,dy,dz,radius):0.f;
}
