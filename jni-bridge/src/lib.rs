use jni::objects::{JByteArray, JClass, JObjectArray, JString};
use jni::sys::{jbyteArray, jlong, jstring};
use jni::JNIEnv;
use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use yuai::ffi;

fn cstr_to_jstring(env: &JNIEnv, ptr: *mut c_char) -> jstring {
    if ptr.is_null() {
        return std::ptr::null_mut();
    }
    let s = unsafe { CStr::from_ptr(ptr) }.to_string_lossy().into_owned();
    ffi::yuai_string_free(ptr);
    env.new_string(s)
        .map(|js| js.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn owned_bytes_to_jbytearray(env: &JNIEnv, ptr: *mut u8, len: usize) -> jbyteArray {
    if ptr.is_null() {
        return std::ptr::null_mut();
    }
    let slice = unsafe { std::slice::from_raw_parts(ptr, len) };
    let arr = env
        .byte_array_from_slice(slice)
        .map(|a| a.into_raw())
        .unwrap_or(std::ptr::null_mut());
    ffi::yuai_bytes_free(ptr, len);
    arr
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_compile<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    source_utf8: JByteArray<'local>,
) -> jbyteArray {
    let Ok(bytes) = env.convert_byte_array(source_utf8) else {
        return std::ptr::null_mut();
    };
    let mut out_len: usize = 0;
    let ptr = ffi::yuai_compile(bytes.as_ptr(), bytes.len(), &mut out_len);
    owned_bytes_to_jbytearray(&env, ptr, out_len)
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmInitWithTarget<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    bundle_bytes: JByteArray<'local>,
    route_json: JString<'local>,
    target_json: JString<'local>,
    out_batch_arr: JObjectArray<'local>,
) -> jlong {
    let Ok(bundle) = env.convert_byte_array(bundle_bytes) else {
        return 0;
    };
    let route_str: String = env
        .get_string(&route_json)
        .map(Into::into)
        .unwrap_or_else(|_| r#"{"path":"/","params":{}}"#.into());
    let target_str: String = env
        .get_string(&target_json)
        .map(Into::into)
        .unwrap_or_else(|_| r#"{"port":"web","form":"desktop","scheme":"light","width":1280}"#.into());

    let Ok(c_route) = CString::new(route_str) else {
        return 0;
    };
    let Ok(c_target) = CString::new(target_str) else {
        return 0;
    };

    let mut out_batch_ptr: *mut c_char = std::ptr::null_mut();
    let handle = ffi::yuai_vm_init_with_target(
        bundle.as_ptr(),
        bundle.len(),
        c_route.as_ptr(),
        c_target.as_ptr(),
        &mut out_batch_ptr,
    );

    if !out_batch_ptr.is_null() {
        let batch_str = unsafe { CStr::from_ptr(out_batch_ptr) }
            .to_string_lossy()
            .into_owned();
        ffi::yuai_string_free(out_batch_ptr);
        if !out_batch_arr.is_null() {
            if let Ok(jstr) = env.new_string(batch_str) {
                let _ = env.set_object_array_element(&out_batch_arr, 0, jstr);
            }
        }
    }

    handle as jlong
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmRestore<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    bundle_bytes: JByteArray<'local>,
    snapshot_bytes: JByteArray<'local>,
) -> jlong {
    let (Ok(bundle), Ok(snap)) = (
        env.convert_byte_array(bundle_bytes),
        env.convert_byte_array(snapshot_bytes),
    ) else {
        return 0;
    };
    let handle = ffi::yuai_vm_restore(bundle.as_ptr(), bundle.len(), snap.as_ptr(), snap.len());
    handle as jlong
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmDispatch<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
    input_json: JString<'local>,
) -> jstring {
    if handle == 0 {
        return std::ptr::null_mut();
    }
    let Ok(input_str) = env.get_string(&input_json) else {
        return std::ptr::null_mut();
    };
    let Ok(c_input) = CString::new(String::from(input_str)) else {
        return std::ptr::null_mut();
    };
    let ptr = ffi::yuai_vm_dispatch(handle as *mut ffi::YuaiVmHandle, c_input.as_ptr());
    cstr_to_jstring(&env, ptr)
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmSetTarget<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
    target_json: JString<'local>,
) -> jstring {
    if handle == 0 {
        return std::ptr::null_mut();
    }
    let Ok(target_str) = env.get_string(&target_json) else {
        return std::ptr::null_mut();
    };
    let Ok(c_target) = CString::new(String::from(target_str)) else {
        return std::ptr::null_mut();
    };
    let ptr = ffi::yuai_vm_set_target(handle as *mut ffi::YuaiVmHandle, c_target.as_ptr());
    cstr_to_jstring(&env, ptr)
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmTreeJson<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
) -> jstring {
    if handle == 0 {
        return std::ptr::null_mut();
    }
    let ptr = ffi::yuai_vm_tree_json(handle as *const ffi::YuaiVmHandle);
    cstr_to_jstring(&env, ptr)
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmStatsJson<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
) -> jstring {
    if handle == 0 {
        return std::ptr::null_mut();
    }
    let ptr = ffi::yuai_vm_stats_json(handle as *const ffi::YuaiVmHandle);
    cstr_to_jstring(&env, ptr)
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmSnapshot<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
) -> jbyteArray {
    if handle == 0 {
        return std::ptr::null_mut();
    }
    let mut out_len: usize = 0;
    let ptr = ffi::yuai_vm_snapshot(handle as *const ffi::YuaiVmHandle, &mut out_len);
    owned_bytes_to_jbytearray(&env, ptr, out_len)
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_vmFree<'local>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
    handle: jlong,
) {
    if handle != 0 {
        ffi::yuai_vm_free(handle as *mut ffi::YuaiVmHandle);
    }
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_snapshotSign<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    snapshot_bytes: JByteArray<'local>,
    secret_bytes: JByteArray<'local>,
) -> jbyteArray {
    let (Ok(snap), Ok(secret)) = (
        env.convert_byte_array(snapshot_bytes),
        env.convert_byte_array(secret_bytes),
    ) else {
        return std::ptr::null_mut();
    };
    let mut out_len: usize = 0;
    let ptr = ffi::yuai_snapshot_sign(
        snap.as_ptr(),
        snap.len(),
        secret.as_ptr(),
        secret.len(),
        &mut out_len,
    );
    owned_bytes_to_jbytearray(&env, ptr, out_len)
}

#[no_mangle]
pub extern "system" fn Java_design_yuai_source_NativeBridge_snapshotVerify<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    signed_bytes: JByteArray<'local>,
    secret_bytes: JByteArray<'local>,
) -> jbyteArray {
    let (Ok(signed), Ok(secret)) = (
        env.convert_byte_array(signed_bytes),
        env.convert_byte_array(secret_bytes),
    ) else {
        return std::ptr::null_mut();
    };
    let mut out_len: usize = 0;
    let ptr = ffi::yuai_snapshot_verify(
        signed.as_ptr(),
        signed.len(),
        secret.as_ptr(),
        secret.len(),
        &mut out_len,
    );
    owned_bytes_to_jbytearray(&env, ptr, out_len)
}
